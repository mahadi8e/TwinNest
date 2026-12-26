package top.niunaijun.blackboxa.bean

import android.content.pm.ApplicationInfo

data class InstalledAppBean(
    val name: String,
    val application: ApplicationInfo,
    val isInstall: Boolean,
    val isSystemApp: Boolean
) {
    val packageName: String get() = application.packageName
}
