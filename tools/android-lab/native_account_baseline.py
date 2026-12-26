#!/usr/bin/env python3
"""Two public native account-entry routes on a disposable, empty Google Play AVD.
Only fixed result categories are printed. No credentials, screenshots, or raw UI are retained.
"""
import os
import re
import shutil
import subprocess
import time
import xml.etree.ElementTree as ET
SERIAL = "emulator-5554"
BASE = ["adb", "-s", SERIAL]

def text_label(text):
    s = " ".join(text.lower().split())
    if "email or phone" in s:
        return "EMAIL_FORM_VISIBLE"
    if "couldn't sign in" in s or "could not sign in" in s or "couldn’t sign in" in s:
        return "SIGN_IN_ERROR"
    if "something went wrong" in s or "try again later" in s:
        return "GENERAL_ERROR"
    if "check your connection" in s or "no internet connection" in s:
        return "NETWORK_ERROR"
    if "checking info" in s or "checking information" in s:
        return "CHECKING_INFO"
    return "UNCONFIRMED"

def classify(xml):
    nodes = list(ET.fromstring(xml).iter("node"))
    text = " ".join((n.get("text","")+" "+n.get("content-desc","")) for n in nodes)
    label = text_label(text)
    if label != "UNCONFIRMED":
        return label, None
    for node in nodes:
        label = node.get("text","").strip().lower()
        kind = {"google":"GOOGLE_OPTION","sign in":"SIGN_IN_BUTTON"}.get(label)
        if kind:
            m = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",node.get("bounds",""))
            if m:
                x1,y1,x2,y2=map(int,m.groups())
                if x2>x1 and y2>y1:
                    return kind,((x1+x2)//2,(y1+y2)//2)
    return "UNCONFIRMED",None

def adb(*args,timeout=20):
    return subprocess.run(BASE+list(args),check=True,text=True,capture_output=True,timeout=timeout).stdout

def focus_kind(text):
    lines=[line for line in text.splitlines() if "mResumedActivity" in line or "topResumedActivity" in line]
    if not lines: return "FOREGROUND_UNKNOWN"
    for p,k in (("com.google.android.gms","GMS"),("com.android.vending","STORE"),("com.android.settings","SETTINGS")):
        if any(p in line for line in lines): return k
    return "OTHER"

def ocr_label():
    if not shutil.which("tesseract"): return "OCR_UNAVAILABLE"
    try:
        pic=subprocess.run(BASE+["exec-out","screencap","-p"],capture_output=True,check=True,timeout=12).stdout
        result=subprocess.run(["tesseract","stdin","stdout","-l","eng","--psm","11"],input=pic,capture_output=True,check=True,timeout=12)
        return text_label(result.stdout.decode("utf-8","replace"))
    except subprocess.SubprocessError:
        return "OCR_UNAVAILABLE"

def run_route(name,action):
    print(name+": START",flush=True)
    try:
        adb(*action)
    except subprocess.SubprocessError:
        print(name+": LAUNCH_FAILED",flush=True)
        return False
    seen=set()
    clicked=set()
    for iteration in range(22):
        try:
            fg=focus_kind(adb("shell","dumpsys","activity","activities"))
            adb("shell","uiautomator","dump","/data/local/tmp/native-account.xml",timeout=12)
            label,point=classify(adb("shell","cat","/data/local/tmp/native-account.xml"))
            state=fg+":"+label
            if state not in seen:
                print(name+": "+state,flush=True); seen.add(state)
            if label=="EMAIL_FORM_VISIBLE" and fg=="GMS":
                print(name+": NATIVE_EMAIL_FORM_VISIBLE (pre-login only)",flush=True)
                return True
            if point and label not in clicked and ((label=="GOOGLE_OPTION" and fg=="SETTINGS") or (label=="SIGN_IN_BUTTON" and fg in ("STORE","GMS"))):
                adb("shell","input","tap",str(point[0]),str(point[1]))
                clicked.add(label)
            if iteration%4==0 and fg in ("GMS","STORE","SETTINGS"):
                hint=ocr_label()
                state=fg+":OCR_"+hint
                if state not in seen:
                    print(name+": "+state,flush=True); seen.add(state)
        except (subprocess.SubprocessError,ET.ParseError):
            if "UI_DUMP_UNAVAILABLE" not in seen:
                print(name+": UI_DUMP_UNAVAILABLE",flush=True); seen.add("UI_DUMP_UNAVAILABLE")
        time.sleep(3)
    print(name+": NATIVE_EMAIL_FORM_UNCONFIRMED",flush=True)
    return False

def run():
    if os.environ.get("GITHUB_ACTIONS")!="true" or os.environ.get("LAB_RUNNER")!="github-hosted":
        raise RuntimeError("Only run on a disposable GitHub-hosted AVD")
    if adb("shell","getprop","ro.kernel.qemu").strip()!="1":
        raise RuntimeError("Not an emulator")
    settings=run_route("SETTINGS",("shell","am","start","-a","android.settings.ADD_ACCOUNT_SETTINGS","--esa","account_types","com.google"))
    store=run_route("PLAY_STORE",("shell","am","start","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p","com.android.vending"))
    print("SUMMARY: settings="+("CONFIRMED" if settings else "UNCONFIRMED")+" play_store="+("CONFIRMED" if store else "UNCONFIRMED"))
    return 0 if settings or store else 1

def self_test():
    assert classify('<hierarchy><node text="Email or phone"/></hierarchy>')[0]=="EMAIL_FORM_VISIBLE"
    assert classify('<hierarchy><node text="Google" bounds="[2,4][10,12]"/></hierarchy>')==("GOOGLE_OPTION",(6,8))
    assert classify('<hierarchy><node text="Sign in" bounds="[10,10][30,30]"/></hierarchy>')==("SIGN_IN_BUTTON",(20,20))
    assert classify('<hierarchy><node text="Sign in"/></hierarchy>')[0]=="UNCONFIRMED"
    assert text_label("Checking info...")=="CHECKING_INFO"
    assert text_label("Couldn't sign in")=="SIGN_IN_ERROR"
    assert text_label("Something went wrong")=="GENERAL_ERROR"
    assert focus_kind("topResumedActivity=ActivityRecord{ com.google.android.gms/.Login}")=="GMS"
    assert focus_kind("not a resumed activity com.google.android.gms")=="FOREGROUND_UNKNOWN"
    print("9 native account UI checks passed")

if __name__=="__main__":
    import sys
    if "--self-test" in sys.argv: self_test()
    else: raise SystemExit(run())
