package top.niunaijun.blackboxa.view.setting

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import top.niunaijun.blackboxa.R

class PermissionsActivity : AppCompatActivity() {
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

/** Lists all shared host permissions; Android remains the authority for grants. */
@Suppress("DEPRECATION")
class PermissionsFragment : PreferenceFragmentCompat() {
    private data class Access(val label: String, val status: String, val detail: String, val intent: Intent? = null)
    private var hostRequests: Set<String> = emptySet()
    private var inventoryAvailable = false
    private val ctx: Context get() = requireContext()
    private val pm: PackageManager get() = ctx.packageManager
    private val packageUri: Uri get() = Uri.parse("package:" + ctx.packageName)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(ctx)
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
        val category = PreferenceCategory(ctx).apply { this.title = title }
        screen.addPreference(category)
        return category
    }

    private fun row(category: PreferenceCategory, title: String, description: String, action: (() -> Unit)? = null): Preference {
        val item = Preference(ctx).apply {
            this.title = title
            summary = description
            isSelectable = action != null
            isPersistent = false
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
            if (name in hostRequests) items[name] = Access(label, state(check), detail, intent)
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

    private fun notificationIntent(): Intent =
        if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName) else details()

    private data class PermissionRow(val name: String, val label: String, val status: String, val intent: Intent? = null)

    private fun rebuild() {
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen
        val declared = try {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        } catch (_: Exception) { null }
        inventoryAvailable = declared != null
        hostRequests = declared.orEmpty()
        // Keep source declarations visible even if Android has filtered a permission
        // for this device. Include any additional merged dependency declarations too.
        val all = (resources.getStringArray(R.array.tn_permission_inventory).toSet() + hostRequests).sorted()
        val overview = category(screen, "All permissions (${all.size})")
        row(overview, "Android app permissions", getString(R.string.tn_permissions_notice)) { open(details()) }
        if (inventoryAvailable) {
            row(overview, "Installed package", "${hostRequests.size} declared on this device • ${all.size} listed in total")
        } else {
            row(overview, "Inventory unavailable", "Source list is available, but Android permission state could not be read.")
        }

        val special = specialAccess()
        val runtime = mutableListOf<PermissionRow>()
        val managed = mutableListOf<PermissionRow>()
        val readOnly = mutableListOf<PermissionRow>()
        val unavailable = mutableListOf<PermissionRow>()

        all.forEach { name ->
            val info = permissionInfo(name)
            val label = permissionLabel(name, info)
            val access = special[name]
            val protection = info?.protectionLevel?.and(PermissionInfo.PROTECTION_MASK_BASE)
            when {
                !inventoryAvailable -> unavailable.add(PermissionRow(name, label, "Installed state unavailable"))
                name !in hostRequests -> unavailable.add(PermissionRow(name, label, "Not declared by installed package on this device"))
                name == "android.permission.POST_NOTIFICATIONS" && Build.VERSION.SDK_INT < 33 ->
                    unavailable.add(PermissionRow(name, "Post notifications", "Not a runtime permission on this Android version"))
                access != null -> managed.add(PermissionRow(name, access.label, access.status + " • " + access.detail, access.intent))
                info == null -> unavailable.add(PermissionRow(name, label, "Not recognized by this Android version"))
                protection == PermissionInfo.PROTECTION_DANGEROUS -> {
                    val status = if (name == "android.permission.POST_NOTIFICATIONS") {
                        state { granted(name) } + " • Notifications " +
                            state { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
                    } else state { granted(name) }
                    runtime.add(PermissionRow(name, label, "$status • Tap to manage in Android",
                        if (name == "android.permission.POST_NOTIFICATIONS") notificationIntent() else details()))
                }
                protection == PermissionInfo.PROTECTION_NORMAL ->
                    readOnly.add(PermissionRow(name, label, state { granted(name) } + " • Install-time; no individual runtime switch"))
                else -> readOnly.add(PermissionRow(name, label, state { granted(name) } +
                    " • System-restricted or special; not a normal runtime switch"))
            }
        }

        fun addRows(title: String, entries: List<PermissionRow>) {
            if (entries.isEmpty()) return
            val section = category(screen, "$title (${entries.size})")
            entries.forEach { item ->
                val action: (() -> Unit)? = item.intent?.let { intent -> { open(intent) } }
                row(section, item.label, item.status + "\n" + item.name, action)
            }
        }
        addRows("Phone permissions", runtime)
        addRows("Special permissions", managed)
        addRows("Automatic or system-controlled", readOnly)
        addRows("Unavailable on this device", unavailable)

        val extras = category(screen, "Other Android access")
        // On older Android versions notifications are controlled separately, even
        // though POST_NOTIFICATIONS is not a supported runtime permission.
        if (Build.VERSION.SDK_INT < 33 || "android.permission.POST_NOTIFICATIONS" !in hostRequests) {
            row(extras, "Notification settings", state { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }) {
                open(notificationIntent())
            }
        }
        row(extras, "Battery optimization",
            (try {
                if ((ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName))
                    "Unrestricted" else "Optimized"
            } catch (_: Exception) { "Unavailable" }) + " • Optional; may increase battery use.") {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        row(extras, "VPN authorization",
            (try { if (VpnService.prepare(ctx) == null) "Authorized (not connection status)" else "Not authorized" }
            catch (_: Exception) { "Unavailable" }) + " • Manage in Android VPN settings.") {
            open(Intent(Settings.ACTION_VPN_SETTINGS))
        }
    }
}
