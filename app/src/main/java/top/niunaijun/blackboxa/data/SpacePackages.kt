package top.niunaijun.blackboxa.data

import android.os.RemoteException
import android.util.Log
import kotlinx.coroutines.delay
import top.niunaijun.blackbox.BlackBoxCore

/** Null means unavailable. Never substitute the phone's package list for a Space. */
internal suspend fun readSpacePackages(userId: Int, retry: Boolean = true): Set<String>? {
    repeat(if (retry) 2 else 1) { attempt ->
        if (attempt > 0) delay(2_000)
        try {
            val service = BlackBoxCore.getBPackageManager().getService()
            service?.getInstalledApplications(0, userId)?.let { apps ->
                return apps.mapTo(HashSet()) { it.packageName }
            }
        } catch (e: RemoteException) {
            Log.w("SpacePackages", "Space disconnected")
        }
    }
    return null
}
