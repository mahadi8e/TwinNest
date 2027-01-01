"""Exercise only our own permission probe inside the pinned clean engine on CI."""
import os
import re
import time
from play_store import adb, find, snapshot, tap, wait_for, stage, report, clone_focused, Failed, report_crashes

HOST = "com.twinspace.cloner"
PROBE = "com.twinnest.permissionprobe"
LABEL = "TwinNest Permission Probe"
COMPONENT = HOST + "/top.niunaijun.blackboxa.view.main.WelcomeActivity"

def ensure(condition, reason):
    if not condition:
        raise Failed(reason)

def launch_host():
    adb("shell", "am", "start", "-W", "-n", COMPONENT, timeout=45)

def open_probe():
    tile = wait_for(LABEL, seconds=65)
    ensure(tile.get("package") == HOST, "PROBE_NOT_IN_HOST_GRID")
    ensure(find(snapshot(), "#spaceName"), "SPACE_NOT_VISIBLE")
    tap(tile)
    wait_for("Request camera", seconds=55)
    ensure(clone_focused(), "PROBE_IS_NOT_RUNNING_INSIDE_HOST")

def add_probe():
    tap(wait_for("#newSpaceCard", "+ new space", seconds=60))
    tap(wait_for("#list_search", "Filter", seconds=35))
    edit = next((n for n in snapshot() if n.get("class", "").endswith("EditText")
                 and n.get("package") == HOST), None)
    ensure(edit, "APP_PICKER_SEARCH_MISSING")
    if edit.get("focused") != "true":
        tap(edit)
    adb("shell", "input", "text", "permissionprobe")
    target = wait_for(PROBE, LABEL, seconds=40)
    ensure(target.get("package") == HOST, "FOREIGN_APP_PICKER")
    tap(target)
    wait_for("#spaceName", seconds=65)
    wait_for(LABEL, seconds=50)

def host_uid():
    match = re.search(r"package:com\.twinspace\.cloner uid:(\d+)\b",
                      adb("shell", "pm", "list", "packages", "-U", HOST))
    ensure(match, "HOST_UID_MISSING")
    return match.group(1)

def probe_log(uid):
    return adb("logcat", "--uid=" + uid, "-d", "-v", "brief", "-s", "TN_PROBE:I")

def request_camera(uid, expected, allow_dialog):
    adb("logcat", "-c")
    tap(wait_for("Request camera", seconds=35))
    until = time.monotonic() + 38
    tapped = False
    while time.monotonic() < until:
        log = probe_log(uid)
        ensure("Request threw" not in log, "PERMISSION_REQUEST_THREW")
        match = re.search(r"Callback 1: (granted|denied|cancelled)", log)
        if match:
            ensure(match.group(1) == expected, "CAMERA_CALLBACK_" + match.group(1).upper() + "_EXPECTED_" + expected.upper())
            wait_for("Request camera", seconds=18)
            ensure(clone_focused(), "CLONE_NOT_FOCUSED_AFTER_CALLBACK")
            text = "\n".join(n.get("text", "") for n in snapshot())
            ensure("Camera: " + expected in text, "CALLBACK_AND_PERMISSION_STATE_MISMATCH")
            report("PASS · camera callback and reported state: " + expected)
            report("Android permission dialog observed · " + ("yes" if tapped else "no"))
            return
        nodes = snapshot()
        option = (find(nodes, "While using the app", "Allow", "Only this time")
                  if allow_dialog else find(nodes, "Don’t allow", "Don't allow", "Deny"))
        if option and option.get("package") in ("com.android.permissioncontroller", "com.google.android.permissioncontroller"):
            tap(option)
            tapped = True
        time.sleep(.6)
    raise Failed("CAMERA_CALLBACK_TIMEOUT")

def main():
    ensure(os.environ.get("GITHUB_ACTIONS") == "true"
           and os.environ.get("LAB_RUNNER") == "github-hosted"
           and os.environ.get("ANDROID_SERIAL") == "emulator-5554"
           and adb("shell", "getprop", "ro.kernel.qemu").strip() == "1", "DISPOSABLE_EMULATOR_REQUIRED")
    uid = host_uid()
    try:
        stage("startup")
        launch_host()
        wait_for("#newSpaceCard", "+ new space", seconds=65)
        report("PASS · host startup")
        stage("cloning")
        add_probe()
        report("PASS · owned probe cloned into a Space")
        open_probe()
        report("PASS · probe launched inside host")
        stage("camera-denied")
        # No real sensors or media are read; check Android permission denial.
        request_camera(uid, "denied", False)
        stage("camera-granted")
        # Grant only the disposable host's permission, not the native probe's.
        adb("shell", "pm", "grant", HOST, "android.permission.CAMERA")
        request_camera(uid, "granted", True)
        stage("restart")
        adb("shell", "am", "force-stop", HOST)
        launch_host()
        open_probe()
        report("PASS · clone reopened after host force-stop")
        stage("second-space")
        adb("shell", "am", "force-stop", HOST)
        launch_host()
        add_probe()
        until = time.monotonic() + 45
        while time.monotonic() < until:
            nodes = snapshot()
            if sum(1 for n in nodes if n.get("resource-id", "").endswith("/spaceName")) >= 2:
                break
            time.sleep(.7)
        else:
            raise Failed("SECOND_SPACE_NOT_VISIBLE")
        report("PASS · two separate Space cards visible")
        report("RESULT · RUNTIME_SMOKE_PASS")
    except Failed as error:
        report("RESULT · FAIL · " + str(error))
        report_crashes(uid, "Runtime")
        raise SystemExit(1) from None

if __name__ == "__main__":
    main()
