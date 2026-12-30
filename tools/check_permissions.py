from collections import Counter
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
NAME = "{http://schemas.android.com/apk/res/android}name"
INVALID = {"android.permission." + name for name in [
    "READ_MEDIA_AURAL_USER_SELECTED", "READ_MEDIA_IMAGES_USER_SELECTED",
    "READ_MEDIA_VIDEO_USER_SELECTED", "READ_MEDIA_AUDIO_USER_SELECTED",
    "READ_MEDIA_VISUAL", "READ_MEDIA_AURAL", "WRITE_SMS", "READ_PROFILE",
    "SEND_RESPOND_VIA_MESSAGE",
    "SEND_SMS", "RECEIVE_MMS", "RECEIVE_SMS", "READ_SMS", "READ_CALL_LOG",
    "WRITE_CALL_LOG", "BODY_SENSORS_BACKGROUND", "READ_PRECISE_PHONE_STATE",
]} | {"android.hardware.usb.host", "android.provider.Telephony.SMS_RECEIVED"}
paths = ["app/src/main/AndroidManifest.xml", "Bcore/src/main/AndroidManifest.xml"]
all_names = []
for path in paths:
    root = ET.parse(ROOT / path).getroot()
    names = [node.attrib[NAME] for node in root.findall("uses-permission")]
    duplicates = [name for name, count in Counter(names).items() if count > 1]
    assert not duplicates, (path, duplicates)
    assert not (set(names) & INVALID), (path, set(names) & INVALID)
    all_names.extend(names)
    print(f"{path}: {len(names)} unique declarations")
# Check legitimate permissions retained by the shared host's manifest.
required = {"android.permission." + name for name in [
    "INTERNET", "ACCESS_NETWORK_STATE", "CAMERA", "RECORD_AUDIO",
    "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE",
    "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "POST_NOTIFICATIONS",
    "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO",
    "READ_MEDIA_VISUAL_USER_SELECTED", "FOREGROUND_SERVICE", "QUERY_ALL_PACKAGES",
]}
assert required <= set(all_names), required - set(all_names)
print(f"PASS: {len(all_names)} source declarations, {len(set(all_names))} distinct names across modules")

inventory = ET.parse(ROOT / "app/src/main/res/values/permission_inventory.xml").getroot()
ui_names = [item.text for item in inventory.find("string-array").findall("item")]
assert len(ui_names) == len(set(ui_names)), "Duplicate source inventory entries"
assert set(ui_names) == set(all_names), (set(all_names) - set(ui_names), set(ui_names) - set(all_names))
print(f"PASS: all {len(ui_names)} distinct source permissions included in the audit inventory")

# Check that the collapsed screen's priority list is a unique subset of the audit inventory.
import re
ui = (ROOT / "app/src/main/java/top/niunaijun/blackboxa/view/setting/PermissionsActivity.kt").read_text()
priority_block = ui.split("private val importantPermissions = linkedMapOf(", 1)[1].split("\n    )", 1)[0]
priority = re.findall(r'"(android\.permission\.[^"]+)"\s+to\s+', priority_block)
assert len(priority) == len(set(priority)) and 0 < len(priority) < len(ui_names)
assert set(priority) <= set(ui_names), set(priority) - set(ui_names)
assert "entries.filterNot { it.name in importantPermissions }" in ui
assert "section.isVisible = showMore" in ui
assert "hostRequests.sorted().forEach" in ui
assert "protection != PermissionInfo.PROTECTION_DANGEROUS" in ui
assert "val byName = (runtime + managed)" in ui
assert "val intent: Intent)" in ui
assert "row(section, label, item.status) { open(item.intent) }" in ui
assert "R.array.tn_permission_inventory" not in ui
assert "Automatic or system-controlled" not in ui
assert "Unavailable on this device" not in ui
assert "VPN authorization" not in ui
assert not (set(priority) & {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE", "android.permission.QUERY_ALL_PACKAGES", "android.permission.FOREGROUND_SERVICE", "android.permission.WAKE_LOCK"})
print(f"PASS: {len(priority)} priority and {len(set(ui_names) - set(priority))} additional source permissions")
