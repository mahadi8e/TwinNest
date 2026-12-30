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

    static void mapAppOpsIdentity(Object[] args, int packageIndex) {
        if (args == null || packageIndex < 1 || packageIndex >= args.length
                || !isCurrentGuest(args[packageIndex])
                || !(args[packageIndex - 1] instanceof Integer)) return;
        int uid = (Integer) args[packageIndex - 1];
        if (uid == BActivityThread.getBUid() || uid == Process.myUid()) {
            args[packageIndex - 1] = Process.myUid();
            args[packageIndex] = BlackBoxCore.getHostPkg();
        }
    }
}
