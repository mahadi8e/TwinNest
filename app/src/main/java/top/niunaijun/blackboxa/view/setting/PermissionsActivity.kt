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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackboxa.R
import java.util.concurrent.Executors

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

/** Reads Android's real HOST permission state. Virtual package flags are not grant evidence. */
@Suppress("DEPRECATION")
class PermissionsFragment : PreferenceFragmentCompat() {
    private data class Access(val label: String, val status: String, val detail: String, val intent: Intent? = null)
    private data class Guest(val space: Int, val packageName: String, val requests: List<String>)
    private data class GuestSnapshot(val apps: List<Guest>, val incomplete: Boolean)
    private val worker = Executors.newSingleThreadExecutor()
    private var generation = 0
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

    override fun onPause() {
        generation++
        super.onPause()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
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

    private fun hostDescription(name: String, special: Map<String, Access>): String {
        if (!inventoryAvailable) return "Host inventory unavailable"
        if (name !in hostRequests) return "Not declared by host on this device"
        special[name]?.let { return "Host: " + it.status }
        if (name == "android.permission.POST_NOTIFICATIONS") {
            return "Host notifications: " + state { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
        }
        val info = permissionInfo(name) ?: return "Host declaration not recognized by Android"
        if ((info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE) == PermissionInfo.PROTECTION_DANGEROUS) {
            return "Host runtime: " + state { granted(name) }
        }
        return "Host package check: " + state { granted(name) } + " (not a guest grant)"
    }

    private fun rebuild() {
        val token = ++generation
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen
        val overview = category(screen, "Manage access")
        row(overview, "Android app permissions", getString(R.string.tn_permissions_notice)) { open(details()) }
        val declared = try {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        } catch (_: Exception) { null }
        inventoryAvailable = declared != null
        hostRequests = declared.orEmpty()
        if (!inventoryAvailable) row(overview, "Inventory unavailable", "Could not read the installed host manifest; open Android settings to review permissions.")

        val special = specialAccess()
        val runtime = category(screen, "Phone permissions")
        val other = mutableListOf<Triple<String, String, String>>()
        hostRequests.sorted().forEach { name ->
            if (name in special || name == "android.permission.POST_NOTIFICATIONS") return@forEach
            val info = permissionInfo(name)
            val label = permissionLabel(name, info)
            val protection = info?.protectionLevel?.and(PermissionInfo.PROTECTION_MASK_BASE)
            val status = hostDescription(name, special)
            if (protection == PermissionInfo.PROTECTION_DANGEROUS) {
                row(runtime, label, "$status • Tap to manage in Android\n$name") { open(details()) }
            } else {
                val explanation = when (protection) {
                    PermissionInfo.PROTECTION_NORMAL -> "$status • Install-time; no individual runtime switch"
                    null -> "Not recognized on this device"
                    else -> "$status • System-restricted or special; not a normal runtime switch"
                }
                other.add(Triple(label, explanation, name))
            }
        }
        row(runtime, "Notifications", state { NotificationManagerCompat.from(ctx).areNotificationsEnabled() } +
            " • Tap to manage in Android") { open(notificationIntent()) }

        val specialSection = category(screen, "Special access")
        special.values.forEach { access ->
            row(specialSection, access.label, access.status + " • " + access.detail) { access.intent?.let { open(it) } }
        }
        row(specialSection, "Battery optimization",
            (try {
                if ((ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName))
                    "Unrestricted" else "Optimized"
            } catch (_: Exception) { "Unavailable" }) + " • Optional; may increase battery use.") {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        row(specialSection, "VPN authorization",
            (try { if (VpnService.prepare(ctx) == null) "Authorized (not connection status)" else "Not authorized" }
            catch (_: Exception) { "Unavailable" }) + " • Manage in Android VPN settings.") {
            open(Intent(Settings.ACTION_VPN_SETTINGS))
        }

        val clones = category(screen, "Clone requests by Space")
        val loading = row(clones, "Checking clones…", "Reading the virtual package manifests; no permissions are requested.")
        // Binder package enumeration stays off the UI thread. Never use virtual grant flags
        // to report actual access, since the engine does not maintain reliable guest grants.
        val ui = activity ?: return
        worker.execute {
            val result = try {
                val core = BlackBoxCore.get()
                var incomplete = false
                val apps = core.users.flatMap { user ->
                    try {
                        core.getInstalledPackages(PackageManager.GET_PERMISSIONS, user.id).map { app ->
                            Guest(user.id, app.packageName, app.requestedPermissions.orEmpty().distinct().sorted())
                        }
                    } catch (_: Exception) { incomplete = true; emptyList<Guest>() }
                }
                GuestSnapshot(apps, incomplete)
            } catch (_: Exception) { GuestSnapshot(emptyList(), true) }
            ui.runOnUiThread {
                if (!isAdded || !isResumed || generation != token) return@runOnUiThread
                clones.removePreference(loading)
                if (result.incomplete) row(clones, "Some clone data unavailable", "The engine could not return every Space; retry by reopening this page.")
                if (result.apps.isEmpty() && !result.incomplete) row(clones, "No clone requests found", "Install an app into a Space to review its manifest.")
                result.apps.sortedWith(compareBy<Guest> { it.space }.thenBy { it.packageName }).forEach { guest ->
                    val missing = guest.requests.count { inventoryAvailable && it !in hostRequests }
                    val description = if (inventoryAvailable) "$missing not declared by host" else "Host inventory unavailable"
                    row(clones, guest.packageName, "Space ID ${guest.space} • ${guest.requests.size} declared requests • $description") {
                        showGuest(guest, special)
                    }
                }
            }
        }

        val automatic = category(screen, "Other declared permissions (read-only)")
        other.forEach { (label, description, name) -> row(automatic, label, "$description\n$name") }
    }

    private fun showGuest(guest: Guest, special: Map<String, Access>) {
        val message = if (guest.requests.isEmpty()) "No permissions returned by the virtual package manifest."
        else guest.requests.joinToString("\n\n") { name -> name + "\n" + hostDescription(name, special) }
        AlertDialog.Builder(ctx)
            .setTitle(guest.packageName)
            .setMessage("Space ID ${guest.space}. The following are declared requests, not verified guest grants. Android controls the shared host access; independent per-clone revocation is not supported.\n\n$message")
            .setPositiveButton("Manage host access") { _, _ -> open(details()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
