package top.niunaijun.blackboxa.view.apps

import androidx.lifecycle.MutableLiveData
import top.niunaijun.blackboxa.bean.AppInfo
import top.niunaijun.blackboxa.data.AppsRepository
import top.niunaijun.blackboxa.view.base.BaseViewModel
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.core.content.edit
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager


class AppsViewModel(private val repo: AppsRepository) : BaseViewModel() {

    val appsLiveData = MutableLiveData<List<AppInfo>>()

    val resultLiveData = MutableLiveData<String>()

    /** (userId, packageName) of each successful clone install; installs only. */
    val cloneSuccessLiveData = MutableLiveData<Pair<Int, String>>()

    val launchLiveData = MutableLiveData<Boolean>()

    // Home's keyed per-space ViewModel survives activity recreation.
    var spaceOperationInFlight = false
    var spaceDeletionInFlight = false

    // Serialize mutations of the engine's shared user registry; UI and launches remain independent.
    companion object { private val mutations = Mutex() }

    
    val updateSortLiveData = MutableLiveData<Boolean>()

    fun getInstalledApps(userId: Int) {
        launchOnUI {
            repo.getVmInstallList(userId, appsLiveData)
        }
    }
    
    
    fun getInstalledAppsWithRetry(userId: Int, maxRetries: Int = 3) {
        var retryCount = 0
        
        fun attemptLoad() {
            launchOnUI {
                repo.getVmInstallList(userId, appsLiveData)
                
                
                val currentApps = appsLiveData.value
                if ((currentApps == null || currentApps.isEmpty()) && retryCount < maxRetries) {
                    retryCount++
                    Log.d("AppsViewModel", "No apps loaded, retrying... (${retryCount}/${maxRetries})")
                    
                    
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        attemptLoad()
                    }, 1000) 
                }
            }
        }
        
        attemptLoad()
    }

    fun install(source: String, userID: Int) {
        launchOnUI {
            mutations.withLock { repo.installApk(source, userID, resultLiveData, cloneSuccessLiveData) }
        }
    }

    fun unInstall(packageName: String, userID: Int) {
        launchOnUI {
            mutations.withLock { repo.unInstall(packageName, userID, resultLiveData) }
        }
    }

    fun deleteSpace(userId: Int) {
        spaceDeletionInFlight = true
        launchOnUI {
            mutations.withLock {
                val context = BlackBoxCore.getContext()
                try {
                    BlackBoxCore.get().deleteUser(userId)
                    AppManager.mRemarkSharedPreferences.edit {
                        remove("Remark$userId")
                        remove("AppList$userId")
                    }
                    resultLiveData.postValue(context.getString(R.string.tn_space_deleted))
                } catch (e: Exception) {
                    Log.e("AppsViewModel", "Space deletion failed", e)
                    resultLiveData.postValue(context.getString(R.string.tn_space_delete_failed))
                }
            }
        }
    }

    fun stopApk(packageName: String, name: String?, userId: Int) {
        launchOnUI {
            val context = BlackBoxCore.getContext()
            try {
                BlackBoxCore.get().stopPackage(packageName, userId)
                resultLiveData.postValue(context.getString(R.string.is_stop, name ?: packageName))
            } catch (e: Exception) {
                Log.e("AppsViewModel", "App stop failed", e)
                resultLiveData.postValue(context.getString(R.string.tn_space_stop_failed))
            }
        }
    }

    fun clearApkData(packageName: String,userID: Int){
        launchOnUI {
            mutations.withLock { repo.clearApkData(packageName,userID,resultLiveData) }
        }
    }

    fun launchApk(packageName: String, userID: Int) {
        launchOnUI {
            repo.launchApk(packageName, userID, launchLiveData)
        }
    }

    fun updateApkOrder(userID: Int,dataList:List<AppInfo>){
        launchOnUI {
            repo.updateApkOrder(userID,dataList)
        }
    }
}