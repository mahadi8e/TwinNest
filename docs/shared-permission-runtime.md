# Shared Android permission state

The virtual runtime now delegates package permission queries, permission
rationale, permission flags and AppOps to Android. It maps only the
current guest's own package/UID to the TwinNest host identity, never
unconditionally grants permission, and lets the real permission
controller handle permission requests and their result tokens.
The single existing Settings > Permissions page remains the host manager.

**Limitations:** the host currently targets SDK 28. Android 13+ granular
media and notification permission requests may behave differently for
this legacy target than for a modern guest. Do not treat a legacy grant,
selected-photo access, or all-files access as proof of a distinct modern
permission grant. A target-SDK migration needs separate compatibility
testing of the virtualization engine. No target change, extra permission,
APK build or release is part of this change.

Device verification (owned test apps, with the user's consent):
- Already-granted camera/microphone: open two Spaces, check both read the
  host's real state without an extra prompt.
- Revoked permission: request from a guest, deny, verify denial; request
  again where Android permits, approve and verify both Spaces.
- Revoke via Android settings; relaunch if Android terminates the UID.
- Test photo/video/audio permissions, notifications, all-files access and
  actual media reads on Realme Android 16; check limited photo access
  separately. Never report a grant solely because a UI reports it.
- Check clone launch/relaunch, audio, and background operation. AppOps
  now returns real OS results, so previously masked incompatibilities may
  become visible and require further work.
