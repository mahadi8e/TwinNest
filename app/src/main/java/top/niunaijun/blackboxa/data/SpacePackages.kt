package top.niunaijun.blackboxa.data

import android.os.RemoteException
import android.util.Log
import kotlinx.coroutines.delay
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.fake.frameworks.BlackManager

/** Null means unavailable. Never substitute the phone's package list for a Space. */
internal suspend fun readSpacePackages(userId: Int, retry: Boolean = true): Set<String>? {
    repeat(if (retry) 2 else 1) { attempt ->
        if (attempt > 0) delay(BlackManager.RETRY_TIMEOUT_MS)
        try {
            val service = BlackBoxCore.getBPackageManager().getServiceWithFallback()
            service?.getInstalledPackageNames(userId)?.let { return it.toHashSet() }
        } catch (e: RemoteException) {
            Log.w("SpacePackages", "Space disconnected")
        }
    }
    return null
}
