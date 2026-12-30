package top.niunaijun.blackbox.fake.service;

import android.os.Process;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;

/** Resolve only the current in-process guest's shared Android identity.
 * Android, not the virtualization layer, decides whether access is allowed.
 */
final class SharedPermissionIdentity {
    private SharedPermissionIdentity() {}

    static boolean isCurrentGuest(Object name) {
        String guest = BActivityThread.getAppPackageName();
        return guest != null && guest.equals(name)
                && !guest.equals(BlackBoxCore.getHostPkg());
    }

    static void mapGuestPackage(Object[] args, int index) {
        if (args != null && index < args.length && isCurrentGuest(args[index])) {
            args[index] = BlackBoxCore.getHostPkg();
        }
    }

    // Android 16 exposes UID and package permission checks on separate Binder paths.
    // Translate only our current in-process guest UID, then let Android decide.
    static void mapGuestUid(Object[] args, int index) {
        if (args == null || index < 0 || index >= args.length
                || !(args[index] instanceof Integer)
                || !isCurrentGuest(BActivityThread.getAppPackageName())) return;
        if ((Integer) args[index] == BActivityThread.getBUid()) {
            args[index] = Process.myUid();
        }
    }

    static void mapPermissionUid(Object[] args) {
        if (args == null || args.length < 2) return;
        // IPackageManager: (permission, uid). IPermissionManager: (uid, permission, device).
        if (args[0] instanceof String && args[1] instanceof Integer) mapGuestUid(args, 1);
        else if (args[0] instanceof Integer && args[1] instanceof String) mapGuestUid(args, 0);
    }

    static void mapAppOpsIdentity(Object[] args, int packageIndex) {
        if (args == null || packageIndex < 1 || packageIndex >= args.length
                || !(args[packageIndex - 1] instanceof Integer)) return;
        int uid = (Integer) args[packageIndex - 1];
        boolean guestPair = isCurrentGuest(args[packageIndex])
                && (uid == BActivityThread.getBUid() || uid == Process.myUid());
        boolean hostNameWithGuestUid = isCurrentGuest(BActivityThread.getAppPackageName())
                && BlackBoxCore.getHostPkg().equals(args[packageIndex])
                && uid == BActivityThread.getBUid();
        if (guestPair || hostNameWithGuestUid) {
            args[packageIndex - 1] = Process.myUid();
            args[packageIndex] = BlackBoxCore.getHostPkg();
        }
    }
}
