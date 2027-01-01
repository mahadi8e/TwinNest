# Clean NewBlackbox engine trial

This is a test branch based on the TwinNest 4.0.11 UI/permission branch.
It replaces the complete `Bcore`, `black-reflection` and `compiler`
directories with the corresponding modules from
[ALEX5402/NewBlackbox](https://github.com/ALEX5402/NewBlackbox/tree/89b59836c66f173756a4ae258cf379a957649820)
(`89b59836c66f173756a4ae258cf379a957649820`, Apache-2.0).
The previous customized runtime implementation is not carried forward.
The upstream license is restored.

Only these three engine files differ from the pinned upstream revision:
- `Bcore/src/main/AndroidManifest.xml`: retain the reviewed TwinNest permission
  declarations and use upstream components; correct the P49 pending process
  declaration to match its actual slot.
- `ClientConfiguration.java`: no default external crash-log destination.
- `LogSender.java`: external network reporting is disabled, including the
  embedded reporting endpoint. TwinNest also explicitly disables the destination
  in its host configuration.

The host adapts Space package queries to the upstream public AIDL interface.
It does not use the device-installed package list as a fallback for a Space.
Package ID, UI layout, existing signing configuration and target SDK are unchanged.
The new experiment uses version 4.0.12.

## Validation and limitations

This branch is not a release and should be tested on a fresh install or isolated
test device using only non-sensitive test data. The existing production build
and its data format are not migrated or verified. Keep a backup; do not uninstall
your current production app just to install a debug-signed APK.

The previous engine's runtime compatibility and relaunch checks specifically test
removed custom implementations. They are not evidence about this clean baseline.
Verify install/launch, permission allow/deny, restart, multiple separate Spaces,
data isolation and idle CPU/battery before considering a production update.
Android 16 real-device support is not established. Split APK and earlier
permission/lifecycle repairs may regress because they were intentionally removed.
