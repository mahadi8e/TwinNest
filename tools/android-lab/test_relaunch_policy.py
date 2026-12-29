"""Compile the actual relaunch policy and records against minimal Android stubs.

Synthetic JVM tests only: no Android process, guest app, account, or permission test.
"""
import pathlib
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
CORE = ROOT / "Bcore/src/main/java/top/niunaijun/blackbox"
BASE = "top/niunaijun/blackbox/"
SOURCES = {
    "android/os/IBinder.java": "package android.os; public interface IBinder { boolean isBinderAlive(); }",
    "android/os/IInterface.java": "package android.os; public interface IInterface { IBinder asBinder(); }",
    "android/os/Binder.java": "package android.os; public class Binder implements IBinder { public boolean isBinderAlive(){ return true; } }",
    "android/os/ConditionVariable.java": "package android.os; public class ConditionVariable {}",
    "android/os/Process.java": "package android.os; public class Process { public static void killProcess(int pid) {} }",
    "android/content/pm/ApplicationInfo.java": "package android.content.pm; public class ApplicationInfo { public String packageName; }",
    "android/content/pm/ActivityInfo.java": "package android.content.pm; public class ActivityInfo { public String packageName,name; }",
    "android/content/ComponentName.java": "package android.content; public class ComponentName { public ComponentName(String p,String n){} }",
    "android/content/Intent.java": "package android.content; public class Intent {}",
    BASE+"core/IBActivityThread.java": "package top.niunaijun.blackbox.core; public interface IBActivityThread extends android.os.IInterface {}",
    BASE+"entity/AppConfig.java": "package top.niunaijun.blackbox.entity; public class AppConfig { public String packageName,processName; public int bpid,buid,uid,callingBUid,userId; public Object token; }",
    BASE+"proxy/ProxyManifest.java": "package top.niunaijun.blackbox.proxy; public class ProxyManifest { public static String getProxyAuthorities(int p){return \"\";} }",
    "RelaunchTest.java": """
import android.os.*;
import android.content.pm.ApplicationInfo;
import java.util.*;
import top.niunaijun.blackbox.core.IBActivityThread;
import top.niunaijun.blackbox.core.system.*;
import top.niunaijun.blackbox.core.system.am.*;
public class RelaunchTest {
    static int checks;
    static class Endpoint implements IBinder, IBActivityThread {
        boolean alive = true;
        public boolean isBinderAlive() { return alive; }
        public IBinder asBinder() { return this; }
    }
    static void check(boolean value, String label) {
        if(!value) throw new AssertionError(label); checks++;
    }
    public static void main(String[] args) {
        ProcessRecord old = new ProcessRecord(new ApplicationInfo(), "test");
        ProcessRecord replacement = new ProcessRecord(new ApplicationInfo(), "test");
        check(!old.hasLiveClient(),"uninitialized not reusable");
        Endpoint client = new Endpoint(), app = new Endpoint();
        old.bActivityThread = client;
        check(!old.hasLiveClient(),"missing application thread");
        old.appThread=app;
        check(old.hasLiveClient(),"both endpoints alive");
        app.alive=false;
        check(!old.hasLiveClient(),"dead application thread");
        app.alive=true; client.alive=false;
        check(!old.hasLiveClient(),"dead client");
        client.alive=true;
        ActivityRecord first = new ActivityRecord();
        first.processRecord=old; first.token=new Binder();
        TaskRecord task = new TaskRecord(1, 1, "test");
        task.addTopActivity(first);
        check(task.getTopActivityRecord()==first && !task.needNewTask(),"live task");
        client.alive=false;
        check(task.needNewTask() && task.getTopActivityRecord()==null,"dead task requires fresh launch");
        replacement.bActivityThread=new Endpoint();
        replacement.appThread=new Endpoint();
        ActivityRecord next = new ActivityRecord();
        next.processRecord=replacement; next.token=new Binder();
        task.addTopActivity(next);
        check(task.getTopActivityRecord()==next,"replacement usable");
        next.finished=true;
        check(task.needNewTask(),"finished replacement and dead old are not reusable");
        Map<String, ProcessRecord> records=new HashMap<>();
        records.put("test",replacement);
        check(!ProcessGeneration.removeIfCurrent(records,"test",old),"delayed callback ignored");
        check(records.get("test")==replacement,"replacement preserved");
        check(ProcessGeneration.removeIfCurrent(records,"test",replacement),"current callback removed");
        check(records.isEmpty(),"removed only current generation");
        check(!ProcessGeneration.removeIfCurrent(records,"test",replacement),"duplicate death ignored");
        Map<String, ProcessRecord> peer=new HashMap<>();
        peer.put("test",old);
        check(!ProcessGeneration.removeIfCurrent(peer,"test",replacement) && peer.get("test")==old,"other record preserved");
        System.out.println("RELAUNCH_POLICY_PASS checks="+checks);
    }
}
"""
}

class RelaunchPolicy(unittest.TestCase):
    def test_actual_records(self):
        with tempfile.TemporaryDirectory() as temporary:
            base = pathlib.Path(temporary)
            for rel, content in SOURCES.items():
                out = base / rel
                out.parent.mkdir(parents=True, exist_ok=True)
                out.write_text(content, encoding="utf-8")
            actual = [CORE / name for name in (
                "core/system/ProcessGeneration.java", "core/system/ProcessRecord.java",
                "core/system/am/ActivityRecord.java", "core/system/am/TaskRecord.java")]
            classes = base / "classes"
            classes.mkdir()
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-d", str(classes),
                            *map(str, base.rglob("*.java")), *map(str, actual)], check=True, timeout=45)
            outcome = subprocess.run(["java", "-cp", str(classes), "RelaunchTest"], check=True,
                                     capture_output=True, text=True, timeout=15)
            self.assertIn("RELAUNCH_POLICY_PASS checks=15", outcome.stdout)
            print(outcome.stdout.strip())

if __name__ == "__main__":
    unittest.main()
