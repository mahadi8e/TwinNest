package top.niunaijun.blackboxa.data

import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import android.webkit.URLUtil
import androidx.lifecycle.MutableLiveData
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.utils.AbiUtils
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.bean.AppInfo
import top.niunaijun.blackboxa.bean.InstalledAppBean
import top.niunaijun.blackboxa.util.MemoryManager
import top.niunaijun.blackboxa.util.getString


class AppsRepository {
    val TAG: String = "AppsRepository"

    companion object {
        // TwinSpace: cache app icons so every Space refresh does not load
        // and re-scale them again from PackageManager. Icons are already
        // capped at 96px (about 36KB each), so 32 entries stay under ~1.2MB.
        // The same Drawable is shared by every ImageView showing it, so
        // callers must never recycle a cached bitmap.
        private val iconCache = android.util.LruCache<String, android.graphics.drawable.Drawable>(32)

        /** Drop all cached icons, e.g. when the system trims memory. */
        @JvmStatic
        fun clearIconCache() {
            iconCache.evictAll()
        }

        /**
         * Google services that are installed in a Space but hidden from
         * the Space grid. They stay installed (the Play Store uses them
         * for sign-in), they just don't show as app icons.
         * - com.google.android.gsf: Services Framework.
         * - com.google.android.gsf.login: Google account login service.
         * Play Store and Play Services are NOT hidden.
         */
        private val HIDDEN_PACKAGES = setOf(
                "com.google.android.gsf",
                "com.google.android.gsf.login"
        )
    }

    
    private fun safeLoadAppLabel(applicationInfo: ApplicationInfo): String {
        return try {
            BlackBoxCore.getPackageManager().getApplicationLabel(applicationInfo).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load label for ${applicationInfo.packageName}: ${e.message}")
            applicationInfo.packageName 
        }
    }

    
    internal fun safeLoadAppIcon(
            applicationInfo: ApplicationInfo
    ): android.graphics.drawable.Drawable? {
        return try {

            // TwinSpace: reuse the cached icon instead of loading and
            // re-scaling it from PackageManager on every refresh.
            val cacheKey = applicationInfo.packageName + "@" + applicationInfo.sourceDir
            iconCache.get(cacheKey)?.let { return it }

            if (MemoryManager.shouldSkipIconLoading()) {
                Log.w(
                        TAG,
                        "Memory usage high (${MemoryManager.getMemoryUsagePercentage()}%), skipping icon for ${applicationInfo.packageName}"
                )
                return null
            }

            val icon = BlackBoxCore.getPackageManager().getApplicationIcon(applicationInfo)


            if (icon is android.graphics.drawable.BitmapDrawable) {
                val bitmap = icon.bitmap

                if (bitmap.width > 96 || bitmap.height > 96) {
                    try {
                        val scaledBitmap =
                                android.graphics.Bitmap.createScaledBitmap(bitmap, 96, 96, true)
                        android.graphics.drawable.BitmapDrawable(
                                BlackBoxCore.getPackageManager()
                                        .getResourcesForApplication(applicationInfo.packageName),
                                scaledBitmap
                        ).also { iconCache.put(cacheKey, it) }
                    } catch (e: Exception) {
                        Log.w(
                                TAG,
                                "Failed to scale icon for ${applicationInfo.packageName}: ${e.message}"
                        )
                        icon.also { iconCache.put(cacheKey, it) }
                    }
                } else {
                    icon.also { iconCache.put(cacheKey, it) }
                }
            } else {
                icon.also { iconCache.put(cacheKey, it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load icon for ${applicationInfo.packageName}: ${e.message}")
            null
        }
    }

    /** Load the picker only when requested. Icons belong to visible rows. */
    suspend fun getInstalledAppList(userId: Int): List<InstalledAppBean> {
        val core = BlackBoxCore.get()
        val apps = BlackBoxCore.getPackageManager().getInstalledApplications(0)
        val installed = readSpacePackages(userId).orEmpty()
        val rows = ArrayList<InstalledAppBean>(apps.size)
        for (app in apps) {
            coroutineContext.ensureActive()
            try {
                if (core.isBlackBoxApp(app.packageName) || !AbiUtils.isSupport(File(app.sourceDir))) continue
                rows.add(InstalledAppBean(
                    safeLoadAppLabel(app), app, app.packageName in installed,
                    app.flags and ApplicationInfo.FLAG_SYSTEM != 0
                ))
            } catch (e: Exception) {
                Log.w(TAG, "Skipping unavailable app in picker", e)
            }
        }
        return rows
    }

    suspend fun getVmInstallList(userId: Int, appsLiveData: MutableLiveData<List<AppInfo>>) {
        try {
            val order = AppManager.mRemarkSharedPreferences.getString("AppList$userId", "").orEmpty()
            var apps: List<ApplicationInfo>? = null
            for (attempt in 0..2) {
                try {
                    apps = BlackBoxCore.get().getInstalledApplications(0, userId)
                    if (apps != null) break
                } catch (e: Exception) {
                    Log.w(TAG, "Space list temporarily unavailable")
                }
                if (attempt < 2) delay(200)
            }
            val visible = apps.orEmpty().filter {
                !it.packageName.isNullOrBlank() && it.packageName !in HIDDEN_PACKAGES
            }
            val sorted = if (order.isEmpty() || visible.size < 2) visible
                         else visible.sortedWith(AppsSortComparator(order.split(",")))
            val items = coroutineScope {
                sorted.map { app ->
                    async {
                        AppInfo(safeLoadAppLabel(app), safeLoadAppIcon(app), app.packageName, false)
                    }
                }.awaitAll()
            }
            appsLiveData.postValue(items)
            if (apps != null) Log.d(TAG, "SPACE_GRID_LOADED")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load Space apps", e)
            appsLiveData.postValue(emptyList())
        }
    }

    fun installApk(
            source: String,
            userId: Int,
            resultLiveData: MutableLiveData<String>,
            cloneSuccessLiveData: MutableLiveData<Pair<Int, String>>? = null
    ) {
        try {
            
            if (source.contains("blackbox") ||
                            source.contains("niunaijun") ||
                            source.contains("vspace") ||
                            source.contains("virtual")
            ) {
                
                try {
                    val blackBoxCore = BlackBoxCore.get()
                    val hostPackageName = BlackBoxCore.getHostPkg()

                    
                    if (!URLUtil.isValidUrl(source)) {
                        val file = File(source)
                        if (file.exists()) {
                            val packageInfo =
                                    BlackBoxCore.getPackageManager()
                                            .getPackageArchiveInfo(source, 0)
                            if (packageInfo != null && packageInfo.packageName == hostPackageName) {
                                resultLiveData.postValue(
                                        "Cannot install BlackBox app from within BlackBox. This would create infinite recursion and is not allowed for security reasons."
                                )
                                return
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not verify if this is BlackBox app: ${e.message}")
                }
            }

            val blackBoxCore = BlackBoxCore.get()
            val installResult =
                    if (URLUtil.isValidUrl(source)) {
                        val uri = Uri.parse(source)
                        blackBoxCore.installPackageAsUser(uri, userId)
                    } else {
                        blackBoxCore.installPackageAsUser(source, userId)
                    }

            if (installResult.success) {
                updateAppSortList(userId, installResult.packageName, true)
                resultLiveData.postValue(getString(R.string.install_success))
                // Dedicated success signal for the clone-time GMS prompt: the
                // shared resultLiveData above carries only a rendered message
                // string (and is shared with uninstall/clear), so success and
                // the cloned package name would otherwise be unrecoverable.
                cloneSuccessLiveData?.postValue(userId to (installResult.packageName ?: ""))
            } else {
                resultLiveData.postValue(getString(R.string.install_fail, installResult.msg))
            }
            scanUser()
        } catch (e: Exception) {
            Log.e(TAG, "Error installing APK: ${e.message}")
            resultLiveData.postValue("Installation failed: ${e.message}")
        }
    }

    fun unInstall(packageName: String, userID: Int, resultLiveData: MutableLiveData<String>) {
        try {
            BlackBoxCore.get().uninstallPackageAsUser(packageName, userID)
            updateAppSortList(userID, packageName, false)
            scanUser()
            resultLiveData.postValue(getString(R.string.uninstall_success))
        } catch (e: Exception) {
            Log.e(TAG, "Error uninstalling APK: ${e.message}")
            resultLiveData.postValue("Uninstallation failed: ${e.message}")
        }
    }

    fun launchApk(packageName: String, userId: Int, launchLiveData: MutableLiveData<Boolean>) {
        try {
            val result = BlackBoxCore.get().launchApk(packageName, userId)
            launchLiveData.postValue(result)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching APK: ${e.message}")
            launchLiveData.postValue(false)
        }
    }

    fun clearApkData(packageName: String, userID: Int, resultLiveData: MutableLiveData<String>) {
        try {
            BlackBoxCore.get().clearPackage(packageName, userID)
            resultLiveData.postValue(getString(R.string.clear_success))
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing APK data: ${e.message}")
            resultLiveData.postValue("Clear failed: ${e.message}")
        }
    }

    
    private fun scanUser() {
        try {
            val blackBoxCore = BlackBoxCore.get()
            // Loop, not recursion: delete trailing empty spaces. Stop when
            // the last space is non-empty, when there are no spaces, or
            // when a delete did not actually remove the space. The old
            // code recursed unconditionally after deleteUser(id), so a
            // no-op delete (the empty space stays) recursed forever and
            // threw StackOverflowError.
            while (true) {
                val userList = blackBoxCore.users
                if (userList.isEmpty()) return
                val id = userList.last().id
                if (blackBoxCore.getInstalledApplications(0, id).isNotEmpty()) return
                val before = userList.size
                blackBoxCore.deleteUser(id)
                AppManager.mRemarkSharedPreferences.edit().apply {
                    remove("Remark$id")
                    remove("AppList$id")
                    apply()
                }
                if (blackBoxCore.users.size >= before) return
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in scanUser: ${e.message}")
        }
    }

    
    private fun updateAppSortList(userID: Int, pkg: String, isAdd: Boolean) {
        try {
            val savedSortList = AppManager.mRemarkSharedPreferences.getString("AppList$userID", "")

            val sortList = linkedSetOf<String>()
            if (savedSortList != null) {
                sortList.addAll(savedSortList.split(","))
            }

            if (isAdd) {
                sortList.add(pkg)
            } else {
                sortList.remove(pkg)
            }

            AppManager.mRemarkSharedPreferences.edit().apply {
                putString("AppList$userID", sortList.joinToString(","))
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating app sort list: ${e.message}")
        }
    }

    
    fun updateApkOrder(userID: Int, dataList: List<AppInfo>) {
        try {
            AppManager.mRemarkSharedPreferences.edit().apply {
                putString("AppList$userID", dataList.joinToString(",") { it.packageName })
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating APK order: ${e.message}")
        }
    }
}
