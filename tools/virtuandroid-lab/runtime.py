"""Unmodified VirtuAndroid UI smoke test, on fresh CI emulator and owned probe only."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

HOST = "io.va.exposed64"
PROBE = "TwinNest Permission Probe"

def adb(*args, timeout=30):
    return subprocess.check_output(["adb", "-s", "emulator-5554", *args], timeout=timeout, text=True, errors="replace")

def report(message):
    print(message, flush=True)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
            print("- " + message, file=f)

def require(condition, reason):
    if not condition:
        raise RuntimeError(reason)

def snapshot():
    try:
        xml = adb("shell", "uiautomator dump /data/local/tmp/va-smoke.xml >/dev/null 2>&1 && cat /data/local/tmp/va-smoke.xml; rm -f /data/local/tmp/va-smoke.xml")
        return [x.attrib for x in ET.fromstring(xml.strip()).iter("node")]
    except (ET.ParseError, subprocess.SubprocessError):
        return []

def find(nodes, *terms):
    for term in terms:
        for node in nodes:
            if term.startswith("#"):
                if node.get("resource-id", "").split("/")[-1] == term[1:]:
                    return node
            elif term.lower() in (node.get("text", "").lower(), node.get("content-desc", "").lower()):
                return node
    return None

def press(node):
    numbers = list(map(int, re.findall(r"\d+", node["bounds"])))
    require(len(numbers) == 4 and numbers[2] > numbers[0] and numbers[3] > numbers[1], "CONTROL_NOT_VISIBLE")
    x, y = (numbers[0] + numbers[2]) // 2, (numbers[1] + numbers[3]) // 2
    adb("shell", "input", "tap", str(x), str(y)); time.sleep(.8)

def focused():
    return "\n".join(x for x in adb("shell", "dumpsys", "window").splitlines() if "mCurrentFocus=" in x)

def wait(*terms, timeout=60):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        nodes = snapshot()
        element = find(nodes, *terms)
        if element and element.get("enabled", "true") != "false":
            return element
        time.sleep(.7)
    raise RuntimeError("CONTROL_MISSING: " + "/".join(terms))

def launch():
    adb("shell", "am", "start", "-W", "-n", HOST + "/io.virtualapp.splash.SplashActivity", timeout=50)
    end = time.monotonic() + 75
    while time.monotonic() < end:
        nodes = snapshot()
        skip = find(nodes, "Request later", "Why?", "Not now", "Cancel", "Don't allow", "Don’t allow")
        if skip:
            press(skip)
            continue
        if "NewHomeActivity" in focused() and not find(nodes, "Welcome!"):
            return
        time.sleep(.7)
    raise RuntimeError("HOST_STARTUP_TIMEOUT")

def open_picker():
    nodes = snapshot()
    add = find(nodes, "Add App", "#widget_button")
    if not add:
        # AOSP Launcher overview opens with a long press on the empty workspace.
        area = find(nodes, "#workspace")
        require(area, "WORKSPACE_NOT_VISIBLE")
        l,t,r,b = list(map(int, re.findall(r"\d+", area["bounds"])))
        x, y = (l+r)//2, (t+b)//2
        adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "1300")
        add = wait("Add App", "#widget_button")
    press(add)
    target = wait(PROBE, timeout=60)
    require(target.get("package") == HOST, "FOREIGN_PICKER")
    press(target)
    press(wait("Install (1)", "#select_app_install_btn"))
    end = time.monotonic() + 70
    while time.monotonic() < end:
        nodes = snapshot()
        done = find(nodes, "DONE", "OK", "Install")
        if done:
            press(done)
            continue
        if find(nodes, PROBE) and "NewHomeActivity" in focused():
            return
        time.sleep(.7)
    raise RuntimeError("CLONE_INSTALL_NOT_CONFIRMED")

def open_probe():
    tile = wait(PROBE, timeout=55)
    require(tile.get("package") == HOST, "NOT_A_VIRTUAL_APP_TILE")
    press(tile)
    wait("Request camera", timeout=70)
    require(HOST in focused(), "PROBE_NOT_RUNNING_IN_HOST")
    report("PASS · owned clone launched within VirtuAndroid")

def camera_request(uid, desired):
    adb("logcat", "-c")
    press(wait("Request camera"))
    end = time.monotonic() + 40
    while time.monotonic() < end:
        log = adb("logcat", "--uid=" + uid, "-d", "-v", "brief", "-s", "TN_PROBE:I")
        require("Request threw" not in log, "PERMISSION_REQUEST_THREW")
        match = re.search(r"Callback 1: (granted|denied|cancelled)", log)
        if match:
            require(match.group(1) == desired, "CAMERA_" + match.group(1).upper() + "_EXPECTED_" + desired.upper())
            wait("Request camera")
            require(HOST in focused(), "CLONE_LOST_AFTER_PERMISSION")
            require("Camera: " + desired in "\n".join(n.get("text", "") for n in snapshot()), "PERMISSION_STATE_MISMATCH")
            report("PASS · camera permission " + desired)
            return
        nodes = snapshot()
        option = find(nodes, "Don't allow", "Don’t allow", "Deny") if desired == "denied" else find(nodes, "While using the app", "Allow", "Only this time")
        if option and option.get("package") in (HOST, "com.android.permissioncontroller", "com.google.android.permissioncontroller"):
            press(option)
        time.sleep(.7)
    raise RuntimeError("CAMERA_CALLBACK_TIMEOUT")

def main():
    require(os.environ.get("GITHUB_ACTIONS") == "true" and os.environ.get("LAB_RUNNER") == "github-hosted" and adb("shell", "getprop", "ro.kernel.qemu").strip() == "1", "DISPOSABLE_EMULATOR_REQUIRED")
    match = re.search(r"package:io\.va\.exposed64 uid:(\d+)\b", adb("shell", "pm", "list", "packages", "-U", HOST))
    require(match, "HOST_UID_NOT_FOUND")
    uid = match.group(1)
    try:
        launch()
        report("PASS · Android 16 host startup")
        open_picker()
        report("PASS · installed own probe as clone")
        open_probe()
        camera_request(uid, "denied")
        adb("shell", "pm", "grant", HOST, "android.permission.CAMERA")
        camera_request(uid, "granted")
        adb("shell", "am", "force-stop", HOST)
        launch()
        open_probe()
        report("PASS · clone reopened after restart")
        report("RESULT · VIRTUANDROID_RUNTIME_PASS")
    except (RuntimeError, subprocess.SubprocessError) as failure:
        report("RESULT · FAIL · " + (str(failure) if isinstance(failure, RuntimeError) else type(failure).__name__))
        log = adb("logcat", "--uid=" + uid, "-d", "-b", "crash", "-v", "brief")
        for marker in ("FATAL EXCEPTION", "Fatal signal", "SIGSEGV", "SIGABRT", "SecurityException", "UnsatisfiedLinkError", "NoSuchMethodError"):
            if marker in log:
                report("Crash marker · " + marker)
        raise SystemExit(1) from None

if __name__ == "__main__":
    main()
