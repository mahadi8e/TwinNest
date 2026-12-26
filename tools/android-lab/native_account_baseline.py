#!/usr/bin/env python3
"""Inspect only the native, empty emulator's public account-add UI.
Never enter credentials, capture account data, or publish raw UI dumps.
"""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

SERIAL = "emulator-5554"

def classify(xml):
    root = ET.fromstring(xml)
    nodes = list(root.iter("node"))
    for n in nodes:
        label = (n.get("text", "") + " " + n.get("content-desc", "")).strip().lower()
        if any(s in label for s in ("email or phone", "email or phone number")):
            return "EMAIL_FORM_VISIBLE", None
    for n in nodes:
        if n.get("text", "").strip().lower() == "google":
            m = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                if x2 > x1 and y2 > y1:
                    return "GOOGLE_OPTION", ((x1+x2)//2, (y1+y2)//2)
    return "UNCONFIRMED", None

def adb(*args, timeout=20):
    return subprocess.run(["adb", "-s", SERIAL, *args], check=True,
                          text=True, capture_output=True, timeout=timeout).stdout

def run():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("LAB_RUNNER") != "github-hosted":
        raise RuntimeError("Only run on a disposable GitHub-hosted AVD")
    if adb("shell","getprop","ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Not an emulator")
    adb("shell","am","start","-a","android.settings.ADD_ACCOUNT_SETTINGS",
        "--esa","account_types","com.google")
    clicked = False
    for _ in range(30):
        try:
            adb("shell","uiautomator","dump","/data/local/tmp/native-account.xml",timeout=12)
            xml = adb("shell","cat","/data/local/tmp/native-account.xml")
            category, point = classify(xml)
            focused = adb("shell","dumpsys","activity","activities")
            foreground = any("com.google.android.gms" in line and
                             ("mResumedActivity" in line or "topResumedActivity" in line)
                             for line in focused.splitlines())
            if category == "EMAIL_FORM_VISIBLE" and foreground:
                print("NATIVE_EMAIL_FORM_VISIBLE (pre-login only)"); return 0
            if category == "GOOGLE_OPTION" and not clicked and point:
                adb("shell","input","tap",str(point[0]),str(point[1]))
                clicked = True
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(3)
    print("NATIVE_EMAIL_FORM_UNCONFIRMED")
    return 1

def self_test():
    assert classify('<hierarchy><node text="Email or phone" /></hierarchy>')[0] == "EMAIL_FORM_VISIBLE"
    assert classify('<hierarchy><node text="Google" bounds="[2,4][10,12]"/></hierarchy>') == ("GOOGLE_OPTION",(6,8))
    assert classify('<hierarchy><node text="Sign in" /></hierarchy>')[0] == "UNCONFIRMED"
    print("3 native account UI parser checks passed")

if __name__ == "__main__":
    import sys
    if "--self-test" in sys.argv:
        self_test()
    else:
        raise SystemExit(run())
