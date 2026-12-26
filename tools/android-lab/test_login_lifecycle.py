"""Exercise activation, cleanup and caller tracking with local Android stand-ins."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
CORE = ROOT / "Bcore/src/main/java/top/niunaijun/blackbox"


def methods(source, first, end):
    start = source.index(first)
    return source[start:source.index(end, start)]


def run_java(source):
    with tempfile.TemporaryDirectory() as folder:
        path = Path(folder) / "Check.java"
        path.write_text(source)
        subprocess.run(["java", "-ea", path], check=True, timeout=30)


class LoginLifecycle(unittest.TestCase):
    def test_release_without_a_binder_or_after_early_completion(self):
        src = (CORE / "core/system/accounts/BAccountManagerService.java").read_text()
        run_java("""
import java.util.*;
class Check implements Connection {
    static class ComponentName {}
    static class AccountManager { static final int ERROR_CODE_REMOTE_EXCEPTION = 1; }
    static class Log { static void w(String tag, String msg) {} }
    static final String TS_ACCT = "test";
    static class IAccountManagerResponse {
        int unlinks;
        IAccountManagerResponse asBinder() { return this; }
        void unlinkToDeath(Check c, int flags) { unlinks++; }
    }
    static class Context {
        int releases;
        void unbindService(Check c) { releases++; }
    }
    final Context mContext = new Context();
    final Map<String, Check> mSessions = new HashMap<>();
    final IAccountManagerResponse client = new IAccountManagerResponse();
    int errors, cancels;
    boolean watching;
    Check() { mSessions.put(toString(), this); mResponse = client; }
    void stopWatching() { watching = false; }
    void startWatching() { watching = true; }
    void cancelTimeout() { cancels++; }
    void onError(int code, String reason) {
        assert code == 1;
        if (getResponseAndClose() != null) errors++;
    }
""" + methods(src, "volatile IAccountManagerResponse mResponse;", "final String mAccountType;")
            + methods(src, "IAccountManagerResponse getResponseAndClose()", "protected boolean checkKeyIntent")
            + methods(src, "private IAccountManagerResponse finishSession(", "protected String toDebugString()")
            + methods(src, "private void bindingRegistered()", "public void cancelTimeout()")
            + methods(src, "private void bindingFailed(", "public abstract void run()") + """
    void verify(int releases, int failures, int unlinks) {
        assert closed && !registered && !watching && mSessions.isEmpty();
        assert cancels == 1 && mResponse == null && client.unlinks == unlinks;
        assert errors == failures && mContext.releases == releases;
    }
    public static void main(String[] args) {
        for (int reason=0; reason<3; reason++) {
            for (boolean early : new boolean[]{false,true}) {
                Check c = new Check();
                if (!early) c.bindingRegistered();
                if (reason == 0) c.onNullBinding(null);
                if (reason == 1) c.onBindingDied(null);
                if (reason == 2) c.onServiceDisconnected(null);
                if (early) c.bindingRegistered();
                c.onServiceDisconnected(null);
                c.binderDied();
                assert c.getResponseAndClose() == null;
                c.verify(1,1,1);
            }
        }
        Check rejected = new Check();
        rejected.onError(1,"bind failure");
        rejected.verify(0,1,1);
        Check gone = new Check();
        gone.binderDied();
        gone.bindingRegistered();
        gone.verify(1,0,0);
        Check ok = new Check();
        ok.bindingRegistered();
        assert ok.getResponseAndClose() == ok.client;
        ok.onBindingDied(null);
        ok.verify(1,0,1);
    }
}
interface Connection {
    void binderDied();
    void onNullBinding(Check.ComponentName name);
    void onBindingDied(Check.ComponentName name);
    void onServiceDisconnected(Check.ComponentName name);
}
""")

    def test_result_recipient_belongs_to_the_same_space(self):
        src = (CORE / "core/system/am/ActivityStack.java").read_text()
        run_java("""
import java.util.*;
class Check {
    static class IBinder {}
    static class ComponentName {}
    static class Info { String packageName = "sender"; }
    static class ActivityRecord {
        IBinder token = new IBinder(), resultTo;
        ComponentName component = new ComponentName();
        Info info = new Info();
        boolean finished;
    }
    static class TaskRecord {
        int userId;
        List<ActivityRecord> activities = new ArrayList<>();
    }
    Map<Integer,TaskRecord> mTasks = new HashMap<>();
    void synchronizeTasks() {}
""" + methods(src, "private ActivityRecord findActivityRecordByToken(", "private TaskRecord findTaskRecordByTaskAffinityLocked")
            + methods(src, "private static IBinder resultRecipient(", '@SuppressWarnings("deprecation")') + """
    public static void main(String[] args) {
        Check c = new Check();
        TaskRecord a = new TaskRecord(), b = new TaskRecord();
        b.userId = 1;
        c.mTasks.put(10, a);
        c.mTasks.put(11, b);
        ActivityRecord sender = new ActivityRecord(), receiver = new ActivityRecord();
        receiver.info.packageName = "receiver";
        a.activities.add(receiver);
        b.activities.add(sender);
        assert c.getCallingPackage(receiver.token,0) == null;
        receiver.resultTo = receiver.token;
        assert c.getCallingPackage(receiver.token,0) == null;
        assert resultRecipient(sender, -1, false, false) == null;
        assert resultRecipient(sender, 0, false, false) == sender.token;
        assert resultRecipient(sender, 0, true, false) == null;
        assert resultRecipient(null, 1, false, false) == null;
        receiver.resultTo = sender.token;
        assert resultRecipient(receiver, -1, false, true) == sender.token;
        assert resultRecipient(receiver, 0, false, true) == null;
        assert c.getCallingActivity(receiver.token,0) == null;
        assert c.getCallingPackage(receiver.token,1) == null;
        b.activities.clear();
        a.activities.add(sender);
        assert "sender".equals(c.getCallingPackage(receiver.token,0));
        assert c.getCallingActivity(receiver.token,0) == sender.component;
        sender.finished = true;
        assert c.getCallingPackage(receiver.token,0) == null;
        assert c.getCallingActivity(null,0) == null;
    }
}
""")

    def test_no_synthetic_launcher_or_expensive_login_probes(self):
        for filename in ("IActivityClientProxy.java", "IActivityManagerProxy.java"):
            source = (CORE / "fake/service" / filename).read_text()
            for method in ("getLaunchedFromPackage", "getLaunchedFromUid", "getCallingActivity",
                           "getCallingPackage"):
                self.assertNotIn('@ProxyMethod("' + method + '")', source)
        service = (CORE / "core/system/accounts/BAccountManagerService.java").read_text()
        add = methods(service, "public void addAccount(IAccountManagerResponse", "public void addAccountAsUser(")
        self.assertIn("mAuthenticator.addAccount(", add)
        self.assertNotIn("logGmsSignInDiagnostics", service)
        self.assertNotIn("GET_ACTIVITIES", add)
        self.assertNotIn("getContentResolver()", add)
        self.assertNotIn("Settings.Secure.ANDROID_ID", (CORE / "app/BActivityThread.java").read_text())
        self.assertNotIn("logPermissionEnforcerProbe", (CORE / "app/dispatcher/AppServiceDispatcher.java").read_text())

    def test_android_permission_checks_remain_in_place(self):
        dispatcher = (CORE / "app/dispatcher/AppServiceDispatcher.java").read_text()
        hooks = (CORE / "fake/hook/HookManager.java").read_text()
        manager = (CORE / "fake/service/IActivityManagerProxy.java").read_text()
        for source in (hooks, dispatcher):
            self.assertNotIn("PermissionEnforcerFix", source)
            self.assertNotIn("IPermissionCheckerProxy", source)
        self.assertNotIn("PERMISSION_GRANTED", manager)
        for method in ("checkPermission", "checkUriPermission", "grantUriPermission", "getCurrentUser"):
            self.assertNotIn('@ProxyMethod("' + method + '")', manager)
        self.assertNotIn("args[permissionIndex] = null", manager)
        self.assertNotIn("args[getPermissionIndex()] = null", manager)
