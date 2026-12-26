"""Check signal delivery and cleanup without contacting Google or Android."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2] / "Bcore/src/main/java/top/niunaijun/blackbox"


def extract(path, start, end):
    text = (ROOT / path).read_text()
    pos = text.index(start)
    return text[pos:text.index(end, pos)]


class AccountDispatch(unittest.TestCase):
    def test_request_and_watchdog(self):
        code = """
class RequestCheck {
    static class RemoteException extends Exception {}
    static class Bundle {}
    static class AccountManager {static final int ERROR_CODE_REMOTE_EXCEPTION = 1;}
    static class BActivityThread {static int getUserId(){ return 8; }}
    static class IAccountManagerResponse {
        int count;
        void onError(int code, String message) throws RemoteException {
            assert code == AccountManager.ERROR_CODE_REMOTE_EXCEPTION;
            count++;
        }
    }
    static class IBAccountManagerService {
        int normal, other;
        boolean fail;
        void addAccount(IAccountManagerResponse r, String a, String t, String[] f, boolean b,
                        Bundle options, int user) throws RemoteException {
            assert user == 8;
            normal++;
            if (fail) throw new RemoteException();
        }
        void addAccountAsUser(IAccountManagerResponse r, String a, String t, String[] f, boolean b,
                              Bundle options, int user) throws RemoteException {
            assert user == 8;
            other++;
            if (fail) throw new RemoteException();
        }
    }
    IBAccountManagerService service;
    IBAccountManagerService getService() { return service; }
    static final String mAccountType = "test", TS_ACCT = "lab";
    static final long mCreationTime = 0, WATCHDOG_TIMEOUT_MS = 20000;
    static class SystemClock {static long elapsedRealtime(){return 20000;}}
    static class Log {static int warnings; static void w(String t, String msg){warnings++;}}
    static class Handler {
        Runnable task;
        void postDelayed(Runnable action, long wait){assert wait==20000; task=action;}
        void removeCallbacks(Runnable action){if(task==action) task=null;}
    }
    Handler mHandler = new Handler();
""" + extract("fake/frameworks/BAccountManager.java", "public void addAccount(IAccountManagerResponse",
              "public void updateCredentials(") + extract(
            "core/system/accounts/BAccountManagerService.java",
            "private boolean finishedWatching;", "IAccountAuthenticator mAuthenticator = null;") + """
    public static void main(String[] args) {
        RequestCheck q = new RequestCheck();
        IAccountManagerResponse response = new IAccountManagerResponse();
        q.addAccount(response,"test",null,null,false,null);
        q.addAccountAsUser(response,"test",null,null,false,null);
        assert response.count==2;
        q.service = new IBAccountManagerService();
        q.addAccount(response,"test",null,null,false,null);
        q.addAccountAsUser(response,"test",null,null,false,null);
        assert response.count==2 && q.service.normal==1 && q.service.other==1;
        q.service.fail = true;
        q.addAccount(response,"test",null,null,false,null);
        q.addAccountAsUser(response,"test",null,null,false,null);
        assert response.count==4 && q.service.normal==2 && q.service.other==2;
        q.stopWatching();
        q.startWatching();
        assert q.mHandler.task == null;
        RequestCheck closed = new RequestCheck();
        closed.startWatching();
        Runnable late = closed.mHandler.task;
        closed.stopWatching();
        assert closed.mHandler.task == null;
        late.run();
        assert Log.warnings == 0;
        RequestCheck waiting = new RequestCheck();
        waiting.startWatching();
        waiting.mHandler.task.run();
        waiting.mHandler.task.run();
        assert Log.warnings == 1;
    }
}
"""
        with tempfile.TemporaryDirectory() as directory:
            (Path(directory) / "RequestCheck.java").write_text(code)
            subprocess.run(["javac", "RequestCheck.java"], cwd=directory, check=True)
            subprocess.run(["java", "-ea", "RequestCheck"], cwd=directory, check=True)

    def test_retired_proxies_are_not_registered(self):
        registry = (ROOT / "fake/hook/HookManager.java").read_text()
        for proxy in ("AndroidIdProxy", "DeviceIdProxy", "AuthenticationProxy", "GmsProxy"):
            self.assertNotIn(proxy, registry)
