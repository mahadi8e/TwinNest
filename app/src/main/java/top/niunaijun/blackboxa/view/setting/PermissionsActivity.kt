package top.niunaijun.blackboxa.view.setting

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import top.niunaijun.blackboxa.view.base.BaseActivity
import androidx.core.app.NotificationManagerCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import top.niunaijun.blackboxa.R

class PermissionsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permissions)
        findViewById<android.view.View>(R.id.permissionsBack).setOnClickListener { finish() }
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.permissionsContent, PermissionsFragment())
                .commit()
        }
    }
}

/** Only user-manageable shared host access; Android is the authority for grants. */
@Suppress("DEPRECATION")
class PermissionsFragment : PreferenceFragmentCompat() {
    private data class Access(val label: String, val status: String, val detail: String, val intent: Intent)
    private var hostRequests: Set<String> = emptySet()
    private var showMore = false
    private val ctx: Context get() = requireContext()
    private val pm: PackageManager get() = ctx.packageManager
    private val packageUri: Uri get() = Uri.parse("package:" + ctx.packageName)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        showMore = savedInstanceState?.getBoolean("tn_show_more", false) ?: false
        preferenceScreen = preferenceManager.createPreferenceScreen(ctx)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("tn_show_more", showMore)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        rebuild()
    }

    private fun details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            try { startActivity(details()) }
            catch (_: Exception) {
                Toast.makeText(ctx, "Open Android Settings > Apps > TwinNest manually.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun category(screen: PreferenceScreen, title: String): PreferenceCategory {
        val category = PreferenceCategory(ctx).apply {
            this.title = title
            isIconSpaceReserved = false
        }
        screen.addPreference(category)
        return category
    }

    private fun row(category: PreferenceCategory, title: String, description: String, action: (() -> Unit)? = null): Preference {
        val item = Preference(ctx).apply {
            this.title = title
            summary = description
            isSelectable = action != null
            isPersistent = false
            isIconSpaceReserved = false
            if (action != null) setOnPreferenceClickListener { action(); true }
        }
        category.addPreference(item)
        return item
    }

    private fun permissionInfo(name: String): PermissionInfo? =
        try { pm.getPermissionInfo(name, 0) } catch (_: Exception) { null }

    private fun permissionLabel(name: String, info: PermissionInfo?): String =
        try { info?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: name.substringAfterLast('.') }
        catch (_: Exception) { name.substringAfterLast('.') }

    private fun granted(name: String): Boolean = ctx.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

    private fun state(check: () -> Boolean): String =
        try { if (check()) "Allowed" else "Not allowed" } catch (_: Exception) { "Unavailable" }

    private fun specialAccess(): Map<String, Access> {
        val items = linkedMapOf<String, Access>()
        fun add(name: String, label: String, detail: String, intent: Intent, check: () -> Boolean) {
            if (name !in hostRequests || !canOpen(intent)) return
            val status = state(check)
            if (status != "Unavailable") items[name] = Access(label, status, detail, intent)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            add("android.permission.MANAGE_EXTERNAL_STORAGE", "All files access",
                "Optional broad file access. Turn on only for features that need it.",
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)) {
                Environment.isExternalStorageManager()
            }
        }
        add("android.permission.SYSTEM_ALERT_WINDOW", "Display over other apps",
            "Only needed for overlay features.", Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)) {
            Settings.canDrawOverlays(ctx)
        }
        add("android.permission.PACKAGE_USAGE_STATS", "Usage access",
            "Allows access to app usage information.", Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
        }
        if (Build.VERSION.SDK_INT >= 34) {
            add("android.permission.USE_FULL_SCREEN_INTENT", "Full screen notifications",
                "Allows supported full-screen notification experiences.",
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)) {
                (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
            }
        }
        return items
    }

    private fun canOpen(intent: Intent): Boolean =
        try { intent.resolveActivity(pm) != null } catch (_: Exception) { false }

    private fun notificationIntent(): Intent =
        if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName) else details()

    private data class PermissionRow(val name: String, val label: String, val status: String, val intent: Intent? = null)

    // Only real permission controls are eligible for the priority section.
    private val importantPermissions = linkedMapOf(
        "android.permission.READ_MEDIA_IMAGES" to "Photos",
        "android.permission.READ_MEDIA_VIDEO" to "Videos",
        "android.permission.READ_MEDIA_AUDIO" to "Music and audio",
        "android.permission.READ_EXTERNAL_STORAGE" to "Files and media (legacy)",
        "android.permission.WRITE_EXTERNAL_STORAGE" to "Write files (legacy)",
        "android.permission.MANAGE_EXTERNAL_STORAGE" to "All files access",
        "android.permission.CAMERA" to "Camera",
        "android.permission.RECORD_AUDIO" to "Microphone",
        "android.permission.ACCESS_FINE_LOCATION" to "Location",
        "android.permission.ACCESS_COARSE_LOCATION" to "Location",
        "android.permission.POST_NOTIFICATIONS" to "Notifications"
    )

    private fun rebuild() {
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen
        val declared = try {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        } catch (_: Exception) { null }
        hostRequests = declared.orEmpty()
        if (declared == null) {
            val section = category(screen, "Permissions")
            row(section, "Android app permissions", "Unable to read permissions. Open Android settings.") { open(details()) }
            return
        }

        val special = specialAccess()
        val runtime = mutableListOf<PermissionRow>()
        val managed = mutableListOf<PermissionRow>()
        // The installed package is authoritative. Source-only, normal, signature
        // and unavailable permissions are intentionally not shown in this UI.
        hostRequests.sorted().forEach { name ->
            val access = special[name]
            if (access != null) {
                managed.add(PermissionRow(name, access.label, access.status + " • " + access.detail, access.intent))
                return@forEach
            }
            val info = permissionInfo(name) ?: return@forEach
            val protection = info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
            if (!name.startsWith("android.permission.") || protection != PermissionInfo.PROTECTION_DANGEROUS) return@forEach
            if (name == "android.permission.POST_NOTIFICATIONS") return@forEach // managed below on every API
            if (name == "android.permission.READ_MEDIA_VISUAL_USER_SELECTED") return@forEach // part of Photos and Videos
            if (name == "android.permission.ACCESS_COARSE_LOCATION" &&
                "android.permission.ACCESS_FINE_LOCATION" in hostRequests) return@forEach
            if (name == "android.permission.WRITE_EXTERNAL_STORAGE" &&
                "android.permission.READ_EXTERNAL_STORAGE" in hostRequests) return@forEach
            if (name == "android.permission.READ_EXTERNAL_STORAGE" &&
                Build.VERSION.SDK_INT >= 33 && ctx.applicationInfo.targetSdkVersion >= 33) return@forEach
            if (name == "android.permission.WRITE_EXTERNAL_STORAGE" &&
                Build.VERSION.SDK_INT >= 30 && ctx.applicationInfo.targetSdkVersion >= 30) return@forEach
            if (!canOpen(details())) return@forEach
            val status = state {
                granted(name) || (name == "android.permission.ACCESS_FINE_LOCATION" &&
                    granted("android.permission.ACCESS_COARSE_LOCATION"))
            }
            if (status == "Unavailable") return@forEach
            val description = when {
                name == "android.permission.ACCESS_FINE_LOCATION" && granted(name) -> "Precise location allowed"
                name == "android.permission.ACCESS_FINE_LOCATION" &&
                    granted("android.permission.ACCESS_COARSE_LOCATION") -> "Approximate location allowed"
                Build.VERSION.SDK_INT >= 34 &&
                    name in setOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO") &&
                    !granted(name) && granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED") ->
                    "Selected photos and videos allowed"
                else -> status
            }
            runtime.add(PermissionRow(name, permissionLabel(name, info),
                "$description • Manage in Android", details()))
        }

        // Notifications are a user-controlled app setting even before API 33.
        val notificationAction = notificationIntent()
        if (canOpen(notificationAction)) {
            val status = state { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
            if (status != "Unavailable") managed.add(PermissionRow("android.permission.POST_NOTIFICATIONS",
                "Notifications", "$status • Manage in Android", notificationAction))
        }

        val batteryAction = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (canOpen(batteryAction)) {
            val status = try {
                if ((ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName))
                    "Unrestricted" else "Optimized"
            } catch (_: Exception) { null }
            if (status != null) managed.add(PermissionRow("battery_optimization", "Battery optimization",
                "$status • Optional; unrestricted use may increase battery use.", batteryAction))
        }

        fun addPermissionRow(section: PreferenceCategory, item: PermissionRow) {
            val label = importantPermissions[item.name] ?: item.label
            row(section, label, item.status) { open(item.intent) }
        }

        val byName = (runtime + managed).associateBy { it.name }
        val important = category(screen, "Important for cloning")
        importantPermissions.keys.mapNotNull { byName[it] }.forEach { addPermissionRow(important, it) }

        val remaining = byName.keys.count { it !in importantPermissions }
        if (remaining == 0) return
        val advanced = mutableListOf<PreferenceCategory>()
        fun showMoreTitle() = if (showMore) "Show less" else "Show more ($remaining)"
        val toggle = row(important, showMoreTitle(), "Other manageable Android access") { }
        toggle.setOnPreferenceClickListener {
            showMore = !showMore
            advanced.forEach { it.isVisible = showMore }
            toggle.title = showMoreTitle()
            true
        }

        fun addRows(title: String, entries: List<PermissionRow>) {
            val others = entries.filterNot { it.name in importantPermissions }
            if (others.isEmpty()) return
            val section = category(screen, title)
            others.forEach { addPermissionRow(section, it) }
            section.isVisible = showMore
            advanced.add(section)
        }
        addRows("Phone permissions", runtime)
        addRows("Special access", managed)
    }
}
