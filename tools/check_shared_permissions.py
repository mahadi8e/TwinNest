"""Source regression checks only; no APK or device runtime is built."""
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "Bcore/src/main/java/top/niunaijun/blackbox/fake/service"
read = lambda n: (root / (n + ".java")).read_text()
pm = read("IPackageManagerProxy")
permission = read("IPermissionManagerProxy")
ops = read("IAppOpsManagerProxy")
identity = read("SharedPermissionIdentity")
activity = read("ActivityManagerCommonProxy")
assert "return PackageManager.PERMISSION_GRANTED" not in pm
assert "REQUESTED_PERMISSION_GRANTED;" in pm
assert "checkPermission(" in pm and "Process.myUid()" in pm
assert "SharedPermissionIdentity.mapGuestPackage(args, 1)" in pm
assert "extends CheckPermission" in pm
assert 'new SharedPermissionQuery("checkPermission")' in permission
assert 'new SharedPermissionQuery("shouldShowRequestPermissionRationale")' in permission
assert 'new SharedPermissionQuery("getPermissionFlags")' in permission
assert "return AppOpsManager.MODE_ALLOWED" not in ops
assert "return super.invoke(proxy, method, args)" in ops
assert "uid == BActivityThread.getBUid() || uid == Process.myUid()" in identity
assert "guest.equals(name)" in identity and "!guest.equals(BlackBoxCore.getHostPkg())" in identity
assert 'android.content.pm.action.REQUEST_PERMISSIONS' in activity
assert activity.index('android.content.pm.action.REQUEST_PERMISSIONS') < activity.index('resolveActivity(')
assert 'new SharedPermissionQuery("checkUidPermission")' in permission
assert '@ProxyMethod("checkUidPermission")' in pm
assert "mapPermissionUid(args)" in pm and "mapPermissionUid(args)" in permission
assert "hostNameWithGuestUid" in identity
assert "Settings.EXTRA_APP_PACKAGE" in activity and "redirectOwnPermissionSettings(intent)" in activity
assert 'if ("android.content.pm.action.REQUEST_PERMISSIONS".equals(intent.getAction()))' in activity
print("PASS: shared permission source regression checks (not a device test)")
