package top.niunaijun.blackbox.utils;

import android.content.Intent;
import android.util.Log;
import android.os.Build;
import java.util.LinkedHashMap;
import java.util.Map;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;

/** Bounded diagnostics of Android's actual decisions; no permission grants. */
public final class PermissionTrace {
    public static final String TAG = "TS_PERM";
    private static final String NAMES = "android.content.pm.extra.REQUEST_PERMISSIONS_NAMES";
    private static final String RESULTS = "android.content.pm.extra.REQUEST_PERMISSIONS_RESULTS";
    private static final Map<String, Object> last = new LinkedHashMap<String, Object>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Object> entry) {
            return size() > 64;
        }
    };
    private PermissionTrace() {}
    private static boolean isPermission(Object p) {
        return p instanceof String && ((String)p).startsWith("android.permission.");
    }
    private static String guest() { return BActivityThread.getAppPackageName(); }

    public static void request(Intent intent, Object resultToken, int requestCode) {
        try {
            Log.i(TAG, "request guest=" + guest() + " api=" + Build.VERSION.SDK_INT
                    + " hostTarget=" + BlackBoxCore.getContext().getApplicationInfo().targetSdkVersion
                    + " tokenPresent=" + (resultToken != null) + " code=" + requestCode
                    + " controller=" + intent.getPackage());
            String[] names = intent.getStringArrayExtra(NAMES);
            if (names != null) for (String name : names) if (isPermission(name)) Log.i(TAG, "requested " + name);
        } catch (RuntimeException ignored) {}
    }

    public static void result(Intent data, int requestCode) {
        try {
            Log.i(TAG, "callback guest=" + guest() + " code=" + requestCode);
            if (data == null) { Log.i(TAG, "callback has no data"); return; }
            String[] names = data.getStringArrayExtra(NAMES);
            int[] results = data.getIntArrayExtra(RESULTS);
            if (names == null || results == null) return;
            for (int i = 0; i < Math.min(names.length, results.length); i++) {
                if (isPermission(names[i])) Log.i(TAG, "callback " + names[i] + " result=" + results[i]);
            }
        } catch (RuntimeException ignored) {}
    }

    public static void stage(Intent intent, String stage) {
        try {
            if (intent != null && "android.content.pm.action.REQUEST_PERMISSIONS".equals(intent.getAction())) {
                Log.i(TAG, stage + " guest=" + guest());
            }
        } catch (RuntimeException ignored) {}
    }

    public static void query(String method, Object[] args, Object result) {
        try {
            String packageName = guest();
            if (args == null || packageName == null || packageName.equals(BlackBoxCore.getHostPkg())
                    || !(result instanceof Number || result instanceof Boolean)) return;
            for (Object value : args) {
                if (!isPermission(value)) continue;
                String key = packageName + ":" + method + ":" + value;
                synchronized (last) {
                    if (result.equals(last.put(key, result))) return;
                }
                Log.i(TAG, "check " + key + " result=" + result);
                return;
            }
        } catch (RuntimeException ignored) {}
    }
}
