package top.niunaijun.blackbox.fake.delegate;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;

import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.MessageDigest;

import black.android.app.BRActivity;
import black.android.app.BRActivityThread;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.fake.hook.HookManager;
import top.niunaijun.blackbox.fake.hook.IInjectHook;
import top.niunaijun.blackbox.fake.service.HCallbackProxy;
import top.niunaijun.blackbox.fake.service.IActivityClientProxy;
import top.niunaijun.blackbox.utils.HackAppUtils;
import top.niunaijun.blackbox.utils.compat.ActivityCompat;
import top.niunaijun.blackbox.utils.compat.ActivityManagerCompat;
import top.niunaijun.blackbox.utils.compat.ContextCompat;

public final class AppInstrumentation extends BaseInstrumentationDelegate implements IInjectHook {

    private static final String TAG = AppInstrumentation.class.getSimpleName();

    private static AppInstrumentation sAppInstrumentation;

    public static AppInstrumentation get() {
        if (sAppInstrumentation == null) {
            synchronized (AppInstrumentation.class) {
                if (sAppInstrumentation == null) {
                    sAppInstrumentation = new AppInstrumentation();
                }
            }
        }
        return sAppInstrumentation;
    }

    public AppInstrumentation() {
    }

    @Override
    public void injectHook() {
        try {
            Instrumentation mInstrumentation = getCurrInstrumentation();
            if (mInstrumentation == this || checkInstrumentation(mInstrumentation))
                return;
            mBaseInstrumentation = (Instrumentation) mInstrumentation;
            BRActivityThread.get(BlackBoxCore.mainThread())._set_mInstrumentation(this);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private Instrumentation getCurrInstrumentation() {
        Object currentActivityThread = BlackBoxCore.mainThread();
        return BRActivityThread.get(currentActivityThread).mInstrumentation();
    }

    @Override
    public boolean isBadEnv() {
        return !checkInstrumentation(getCurrInstrumentation());
    }

    private boolean checkInstrumentation(Instrumentation instrumentation) {
        if (instrumentation instanceof AppInstrumentation) {
            return true;
        }
        Class<?> clazz = instrumentation.getClass();
        if (Instrumentation.class.equals(clazz)) {
            return false;
        }
        do {
            assert clazz != null;
            Field[] fields = clazz.getDeclaredFields();
            for (Field field : fields) {
                if (Instrumentation.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    try {
                        Object obj = field.get(instrumentation);
                        if ((obj instanceof AppInstrumentation)) {
                            return true;
                        }
                    } catch (Exception e) {
                        return false;
                    }
                }
            }
            clazz = clazz.getSuperclass();
        } while (!Instrumentation.class.equals(clazz));
        return false;
    }

    private void checkHCallback() {
        HookManager.get().checkEnv(HCallbackProxy.class);
    }

    private void checkActivity(Activity activity) {
        Log.d(TAG, "callActivityOnCreate: " + activity.getClass().getName());
        diagAuthActivity(activity);
        HackAppUtils.enableQQLogOutput(activity.getPackageName(), activity.getClassLoader());
        checkHCallback();
        HookManager.get().checkEnv(IActivityClientProxy.class);
        ActivityInfo info = BRActivity.get(activity).mActivityInfo();
        ContextCompat.fix(activity);
        ActivityCompat.fix(activity);
        if (info.theme != 0) {
            activity.getTheme().applyStyle(info.theme, true);
        }
        ActivityManagerCompat.setActivityOrientation(activity, info.screenOrientation);
    }

    // ---------------------------------------------------------------
    // TwinSpace, 2026-12-29 (bundled diagnostic build): record the
    // identity a Google sign-in activity can see at creation --
    // intent, extras, referrer, calling/launched-from package,
    // Binder caller -- plus, once per GMS process, the checkin
    // suspects (signing hashes as the guest PackageManager reports
    // them, Play services availability, Android ID presence, and
    // DNS/TCP reachability of the checkin host; no data is sent).
    // Log-only under TS_ACCT; never blocks or alters the launch.
    // ---------------------------------------------------------------
    private static volatile boolean sCheckinDiagDone = false;

    private void diagAuthActivity(Activity activity) {
        try {
            String cls = activity.getClass().getName();
            boolean auth = cls.contains("Account") || cls.contains("Auth")
                    || cls.contains("Login") || cls.contains("Unpacking")
                    || cls.contains("Intro") || cls.contains("Picker")
                    || cls.contains("PreAdd");
            if (!auth) {
                return;
            }
            String pkg = activity.getPackageName();
            Log.d("TS_ACCT", "DIAG activity " + cls + " pkg=" + pkg
                    + " taskId=" + activity.getTaskId()
                    + " callingUid=" + Binder.getCallingUid()
                    + " callingPid=" + Binder.getCallingPid()
                    + " myUid=" + Process.myUid() + " myPid=" + Process.myPid());
            Intent intent = activity.getIntent();
            if (intent != null) {
                Log.d("TS_ACCT", "DIAG intent action=" + intent.getAction()
                        + " component=" + intent.getComponent()
                        + " package=" + intent.getPackage()
                        + " data=" + diagTrunc(String.valueOf(intent.getData()), 120)
                        + " flags=0x" + Integer.toHexString(intent.getFlags()));
                Bundle extras = intent.getExtras();
                if (extras == null) {
                    Log.d("TS_ACCT", "DIAG extras=null");
                } else {
                    for (String key : extras.keySet()) {
                        Object v = null;
                        try {
                            v = extras.get(key);
                        } catch (Throwable ignored) {
                        }
                        String vs = v == null ? "null"
                                : v instanceof String ? diagTrunc((String) v, 120)
                                : v.getClass().getSimpleName() + ":" + diagTrunc(String.valueOf(v), 80);
                        Log.d("TS_ACCT", "DIAG extra " + key + "=" + vs);
                    }
                }
            }
            Uri referrer = null;
            try {
                referrer = activity.getReferrer();
            } catch (Throwable ignored) {
            }
            Log.d("TS_ACCT", "DIAG referrer=" + referrer);
            String callingPkg = null;
            Object callingAct = null;
            String launchedFrom = null;
            try {
                callingPkg = activity.getCallingPackage();
            } catch (Throwable ignored) {
            }
            try {
                callingAct = activity.getCallingActivity();
            } catch (Throwable ignored) {
            }
            try {
                Object v = Activity.class.getMethod("getLaunchedFromPackage").invoke(activity);
                launchedFrom = String.valueOf(v);
            } catch (Throwable ignored) {
            }
            Log.d("TS_ACCT", "DIAG identity getCallingPackage=" + callingPkg
                    + " getCallingActivity=" + callingAct
                    + " getLaunchedFromPackage=" + launchedFrom);
            if (!sCheckinDiagDone && "com.google.android.gms".equals(pkg)) {
                sCheckinDiagDone = true;
                diagCheckin(activity.getApplicationContext());
            }
        } catch (Throwable t) {
            Log.d("TS_ACCT", "DIAG activity failed " + t);
        }
    }

    private void diagCheckin(final Context context) {
        new Thread(() -> {
            try {
                PackageManager pm = context.getPackageManager();
                for (String p : new String[]{"com.google.android.gms", "com.android.vending",
                        BlackBoxCore.getHostPkg()}) {
                    Log.d("TS_ACCT", "DIAG checkin sig " + p + "=" + diagSigHash(pm, p));
                }
                String androidId = null;
                try {
                    androidId = Settings.Secure.getString(context.getContentResolver(),
                            Settings.Secure.ANDROID_ID);
                } catch (Throwable ignored) {
                }
                Log.d("TS_ACCT", "DIAG checkin androidId=" + (androidId == null ? "null"
                        : "0".equals(androidId) ? "zero"
                        : "present(len=" + androidId.length() + ")"));
                try {
                    Class<?> c = Class.forName("com.google.android.gms.common.GoogleApiAvailability");
                    Object inst = c.getMethod("getInstance").invoke(null);
                    Object code = c.getMethod("isGooglePlayServicesAvailable", Context.class)
                            .invoke(inst, context);
                    Log.d("TS_ACCT", "DIAG checkin playServicesAvailable=" + code);
                } catch (Throwable t) {
                    Log.d("TS_ACCT", "DIAG checkin playServicesAvailable failed " + t);
                }
                try {
                    InetAddress[] addrs = InetAddress.getAllByName("android.clients.google.com");
                    Log.d("TS_ACCT", "DIAG checkin dns android.clients.google.com -> "
                            + addrs.length + " addr, first="
                            + (addrs.length > 0 ? addrs[0].getHostAddress() : "none"));
                    if (addrs.length > 0) {
                        Socket socket = new Socket();
                        try {
                            socket.connect(new InetSocketAddress(addrs[0], 443), 3000);
                            Log.d("TS_ACCT", "DIAG checkin tcp443 connected");
                        } finally {
                            try {
                                socket.close();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.d("TS_ACCT", "DIAG checkin network failed " + t);
                }
            } catch (Throwable t) {
                Log.d("TS_ACCT", "DIAG checkin failed " + t);
            }
        }, "ts-diag-checkin").start();
    }

    private String diagSigHash(PackageManager pm, String pkg) {
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            if (pi.signingInfo == null) {
                return "no-signingInfo";
            }
            Signature[] sigs = pi.signingInfo.getApkContentsSigners();
            if (sigs == null || sigs.length == 0) {
                return "no-signers";
            }
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sigs[0].toByteArray());
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Throwable t) {
            return "failed:" + t.getClass().getSimpleName();
        }
    }

    private static String diagTrunc(String s, int max) {
        if (s == null) {
            return "null";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...(len=" + s.length() + ")";
    }

    @Override
    public Application newApplication(ClassLoader cl, String className, Context context) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        ContextCompat.fix(context);

        return super.newApplication(cl, className, context);
    }

    @Override
    public void callActivityOnCreate(Activity activity, Bundle icicle, PersistableBundle persistentState) {
        checkActivity(activity);
        super.callActivityOnCreate(activity, icicle, persistentState);
    }

    @Override
    public void callActivityOnCreate(Activity activity, Bundle icicle) {
        checkActivity(activity);
        super.callActivityOnCreate(activity, icicle);
    }

    @Override
    public void callApplicationOnCreate(Application app) {
        checkHCallback();
        super.callApplicationOnCreate(app);
    }

    public Activity newActivity(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        try {
            return super.newActivity(cl, className, intent);
        } catch (ClassNotFoundException e) {
            return mBaseInstrumentation.newActivity(cl, className, intent);
        }
    }
}
