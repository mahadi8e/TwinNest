package top.niunaijun.blackbox.fake.service;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import top.niunaijun.blackbox.app.BActivityThread;

/**
 * TwinSpace, 2026-12-29 (bundled diagnostic build): log-only helpers
 * for the Google sign-in investigation. AccountIntro still strips
 * privileged extras for an "untrusted launcher" and GMS checkin
 * still times out in a Space; neither getCallingPackage nor
 * getLaunchedFromPackage hooks fired in the last device log, so the
 * launcher identity comes from somewhere else (referrer, intent
 * extras, task info, or a Binder/signature check). These helpers
 * record which identity APIs GMS/Play Store guests actually call
 * and what they return. Everything logs under TS_ACCT (exported)
 * and changes no behaviour.
 */
public final class DiagLog {

    private static final AtomicInteger sTaskLogs = new AtomicInteger();
    private static final AtomicInteger sPmLogs = new AtomicInteger();

    private DiagLog() {
    }

    /** True only inside a Google Play services / Play Store guest. */
    public static boolean isGmsOrVendingGuest() {
        try {
            String p = BActivityThread.getAppProcessName();
            return p != null && (p.startsWith("com.google.android.gms")
                    || p.startsWith("com.android.vending"));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Cap PackageManager diagnostic lines per guest process. */
    public static boolean shouldLogPm() {
        return isGmsOrVendingGuest() && sPmLogs.incrementAndGet() <= 40;
    }

    /** Log a task-info query result (RunningTaskInfo/RecentTaskInfo). */
    public static void taskResult(String method, Object result) {
        try {
            if (!isGmsOrVendingGuest()) {
                return;
            }
            if (sTaskLogs.incrementAndGet() > 30) {
                return;
            }
            StringBuilder sb = new StringBuilder("DIAG ").append(method)
                    .append(" proc=").append(BActivityThread.getAppProcessName());
            Object list = unwrapList(result);
            if (list instanceof List) {
                List<?> items = (List<?>) list;
                sb.append(" size=").append(items.size());
                for (int i = 0; i < Math.min(items.size(), 3); i++) {
                    Object item = items.get(i);
                    sb.append(" [").append(i).append("] top=").append(field(item, "topActivity"))
                            .append(" base=").append(field(item, "baseActivity"))
                            .append(" orig=").append(field(item, "origActivity"));
                }
            } else if (result == null) {
                sb.append(" result=null");
            } else {
                sb.append(" result=").append(result.getClass().getSimpleName())
                        .append(" top=").append(field(result, "topActivity"))
                        .append(" base=").append(field(result, "baseActivity"))
                        .append(" orig=").append(field(result, "origActivity"));
            }
            Log.d("TS_ACCT", sb.toString());
        } catch (Throwable t) {
            Log.d("TS_ACCT", "DIAG taskResult failed " + t);
        }
    }

    /** ParceledListSlice -> its list; anything else unchanged. */
    private static Object unwrapList(Object result) {
        if (result == null || result instanceof List) {
            return result;
        }
        try {
            Method getList = result.getClass().getMethod("getList");
            Object list = getList.invoke(result);
            return list != null ? list : result;
        } catch (Throwable t) {
            return result;
        }
    }

    private static Object field(Object o, String name) {
        if (o == null) {
            return null;
        }
        try {
            Field f = o.getClass().getField(name);
            return f.get(o);
        } catch (Throwable t) {
            try {
                Field f = o.getClass().getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (Throwable t2) {
                return "-";
            }
        }
    }
}
