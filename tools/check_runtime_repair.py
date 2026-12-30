"""JVM compatibility and source checks; not an Android/device test."""
from pathlib import Path
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
base = root / "Bcore/src/main/java/top/niunaijun/blackbox"
read = lambda name: (base / name).read_text()
java = shutil.which("java")
assert java, "Java 21 is required"
javac = [shutil.which("javac")] if shutil.which("javac") else [java, "-m", "jdk.compiler/com.sun.tools.javac.Main"]
with tempfile.TemporaryDirectory() as folder:
    p = Path(folder)
    source = p / "RuntimeCompatTest.java"
    source.write_text("""
import java.util.*;
import top.niunaijun.blackbox.utils.compat.BindFlagCompat;
import top.niunaijun.blackbox.utils.compat.ActivityStartReflection;
import top.niunaijun.blackbox.utils.compat.ClientTransactionCompat;
public class RuntimeCompatTest {
    static int checks = 0;
    static void check(boolean ok) { if (!ok) throw new AssertionError("check " + checks); checks++; }
    static class Legacy {
        private List<String> mActivityCallbacks = List.of("launch");
        private Object mActivityToken = "legacy";
    }
    static class Modern {
        private List<String> mTransactionItems = List.of("launch", "destroy");
        private List<String> mActivityCallbacks = null;
        private Object mActivityToken = null;
    }
    static class EmptyModern {
        private List<String> mTransactionItems = List.of();
        private List<String> mActivityCallbacks = List.of("legacy");
    }
    static class ItemBase { private Object mActivityToken = "item"; }
    static class Item extends ItemBase {}
    static class GetterItem { public Object getActivityToken() { return "getter"; } }
    static class BaseInstrumentation {
        int calls;
        protected String execStartActivity(String arg) {
            calls++;
            if ("denied".equals(arg)) throw new SecurityException("denied");
            return arg;
        }
    }
    static class ChildInstrumentation extends BaseInstrumentation {}
    public static void main(String[] ignored) throws Throwable {
        int external = 0x80000000;
        Object old = BindFlagCompat.clearExternalService(external | 5, external);
        check(old instanceof Integer && ((Integer) old) == 5);
        long highBits = (1L << 45) | (1L << 60) | 13L;
        Object modern = BindFlagCompat.clearExternalService(highBits | Integer.toUnsignedLong(external), external);
        check(modern instanceof Long && ((Long) modern) == highBits);
        check(BindFlagCompat.clearExternalService(0L, external).equals(0L));
        check(BindFlagCompat.clearExternalService(7, external).equals(7));
        try { BindFlagCompat.clearExternalService("bad", external); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { checks++; }
        check(ClientTransactionCompat.items(new Legacy()).equals(List.of("launch")));
        check(ClientTransactionCompat.items(new Modern()).equals(List.of("launch", "destroy")));
        check(ClientTransactionCompat.items(new EmptyModern()).equals(List.of("legacy")));
        check(ClientTransactionCompat.items(new Object()) == null);
        check(ClientTransactionCompat.token(new Legacy(), new Object()).equals("legacy"));
        check(ClientTransactionCompat.token(new Modern(), new Item()).equals("item"));
        check(ClientTransactionCompat.token(new Modern(), new GetterItem()).equals("getter"));
        check(ClientTransactionCompat.token(new Modern(), new Object()) == null);
        check(ClientTransactionCompat.read(new Object(), null, "absent") == null);
        ChildInstrumentation instrument = new ChildInstrumentation();
        check("ok".equals(ActivityStartReflection.invoke(instrument, new Class<?>[]{String.class}, new Object[]{"ok"})));
        check(instrument.calls == 1);
        try {
            ActivityStartReflection.invoke(instrument, new Class<?>[]{String.class}, new Object[]{"denied"});
            throw new AssertionError("expected denial");
        } catch (SecurityException e) { check("denied".equals(e.getMessage())); }
        check(instrument.calls == 2);
        try {
            ActivityStartReflection.invoke(instrument, new Class<?>[]{int.class}, new Object[]{1});
            throw new AssertionError("expected absent method");
        } catch (NoSuchMethodException e) { checks++; }
        check(instrument.calls == 2);
        System.out.println("PASS: " + checks + " JVM runtime compatibility checks");
    }
}
""")
    subprocess.run(javac + ["-d", folder, str(source),
        str(base / "utils/compat/BindFlagCompat.java"),
        str(base / "utils/compat/ClientTransactionCompat.java"),
        str(base / "utils/compat/ActivityStartReflection.java")], check=True)
    subprocess.run([java, "-cp", folder, "RuntimeCompatTest"], check=True)

svc = read("fake/service/IActivityManagerProxy.java")
thread = read("app/BActivityThread.java")
dispatch = read("app/dispatcher/AppServiceDispatcher.java")
active = read("core/system/am/ActiveServices.java")
record = read("entity/ServiceRecord.java")
callback = read("fake/service/HCallbackProxy.java")
trace = read("utils/PermissionTrace.java")
activity = read("fake/service/ActivityManagerCommonProxy.java")
export = (root / "app/src/main/java/top/niunaijun/blackboxa/util/LogExporter.kt").read_text()
stop = dispatch.split("public void stopService(Intent intent)", 1)[1].split("private ServiceRecord findRecord", 1)[0]
unbind = dispatch.split("public boolean onUnbind(Intent proxyIntent)", 1)[1].split("public IBinder peekService", 1)[0]
bind = svc.split("public static Object BindServiceCommon", 1)[1].split("private static int getFlagsIndex", 1)[0]
checks = [
    "BindFlagCompat.clearExternalService" in bind,
    "int flags = MethodParameterUtils.toInt" not in bind,
    "throw e.getCause() != null ? e.getCause() : e" in bind,
    "failed (not retried)" in bind,
    "finally {" in thread and "completed.open();" in thread,
    "Guest main looper is shutting down" in thread,
    "mService.remove" in stop and stop.index("mService.remove") < stop.index(".onDestroy()"),
    "mHandler.post(stop)" in stop,
    "getOrCreateService(" not in unbind,
    "unbindRecord.getBindCount() <= 0" in unbind,
    "record.setRebind(rebind)" in unbind,
    "AtomicInteger mStartId = new AtomicInteger(0)" in active,
    "mStartId.incrementAndGet()" in active,
    "unbindService(binder, userId)" in active,
    "mBounds.computeIfAbsent" in record,
    "Math.max(0, count - 1)" in record,
    "ClientTransactionCompat.items" in callback,
    "ClientTransactionCompat.token" in callback,
    "tracePermissionResults(msg.obj)" in callback,
    "PermissionTrace.result(" in callback,
    "PermissionTrace.request(" in activity,
    "PermissionTrace.query(" in read("fake/service/IPermissionManagerProxy.java"),
    "PermissionTrace.query(" in read("fake/service/IPackageManagerProxy.java"),
    "grantRuntimePermission" not in trace,
    "size() > 64" in trace,
    "TS_PERM:I" in export and "permission diagnostics (Android decisions)" in export,
    "MAX_CRASH_LINES = 400" in export,
    "RECENT_LOG_MS = 30L * 60 * 1000" in export and "appStartWallMs" not in export,
    export.count("isRecent(line)") == 3,
    "PermissionTrace.stage(intent" in read("fake/delegate/BaseInstrumentationDelegate.java"),
    "ActivityStartReflection.invoke" in read("fake/delegate/BaseInstrumentationDelegate.java"),
    "previous.uncaughtException(thread, throwable)" in read("utils/CrashMonitor.java"),
    "boolean recovered = attemptCrashRecovery(crashInfo)" not in read("utils/CrashMonitor.java"),
    "StackTraceFilter.install();" not in read("BlackBoxCore.java"),
    "installSignalHandlers();" not in read("utils/NativeCrashPrevention.java"),
    read("fake/hook/ClassInvocationStub.java").count("catch (java.lang.reflect.InvocationTargetException e)") == 2,
    "XiaomiSecurityBypass" not in read("fake/service/IPackageManagerProxy.java"),
    "returning safe default" not in svc,
    "twinnestModernPermissionTrial" in (root / "build.gradle").read_text(),
    "variantBuilder.enable = false" in (root / "app/build.gradle").read_text(),
]
assert all(checks), [i + 1 for i, result in enumerate(checks) if not result]
print(f"PASS: {len(checks)} runtime/diagnostic source regression checks (not a device test)")
