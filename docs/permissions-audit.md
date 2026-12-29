# Permissions and clone access audit

Scope: TwinNest UI branch, existing TwinSpace host and Bcore manifest. The application ID is unchanged. The permission cleanup below removes invalid, obsolete and unusable declarations without adding permissions.

- Before cleanup, the application and Bcore source manifests contained 74 distinct `uses-permission` name strings (before manifest merging, OS/version filtering and dependency contributions). This is **not** 74 permissions granted. Several entries are legacy, OS-version-specific, restricted, or unrecognized on some devices. The installed package is queried dynamically rather than relying on a fixed list.
- Runtime permission state is read from Android for the host package. Foreground/background, sensor privacy, app-op and device-specific restrictions may still limit actual capability. Install-time and system-controlled permissions are shown read-only.
- All-files, overlay, usage, notification, full-screen notification, battery optimization, and VPN authorization use their corresponding platform checks and settings screens when applicable. VPN authorization does not establish that the VPN is connected.
- The Permissions center now shows a single shared host inventory, without per-clone request rows. Source declarations are listed even when Android filters them on a device, and additional installed dependency declarations are included. A CI check keeps the resource list synchronized with the source manifests. Ten common host capabilities are displayed first. Other declarations and optional battery/VPN access are collapsed behind Show more by default; this affects display order only, not permission grants. The expansion state is retained on return from Android settings and during recreation.
- The host's shared Android permissions affect all Spaces. Individual guest grant/revoke is not implemented; a separate OS-enforced identity or a thoroughly audited engine-level access policy would be needed. No extra access is requested just to improve compatibility.
- Storage access is no longer prompted at every home startup; it can be managed explicitly in the center. A storage-dependent feature may fail or be limited after revocation.
- On return from Settings, the center refreshes actual state. Android may restart the host after permission revocation.

## Manifest cleanup

- Removed 51 identical repeated declarations inside Bcore and 22 occurrences of 11 distinct invalid/obsolete/restricted names. Across the two source manifests, declarations decreased from 139 to 66 and unique names from 74 to 63. Cross-module overlap is intentional; the app-level storage SDK qualifier and tools attributes were preserved.
- Incorrect media names: READ_MEDIA_AURAL_USER_SELECTED, READ_MEDIA_IMAGES_USER_SELECTED, READ_MEDIA_VIDEO_USER_SELECTED, READ_MEDIA_AUDIO_USER_SELECTED, READ_MEDIA_VISUAL and READ_MEDIA_AURAL. Retained real READ_MEDIA_VISUAL_USER_SELECTED, READ_MEDIA_IMAGES, READ_MEDIA_VIDEO and READ_MEDIA_AUDIO. Removed the six incorrect media name comparisons from the existing engine permission classification (no new grant behavior).
- USB host is a hardware feature, not a permission; SMS_RECEIVED is a broadcast action, not a permission. Removed incorrect declaration strings without changing USB or SMS features.
- WRITE_SMS was removed by AOSP before this project's minimum API 24; READ_PROFILE is marked removed; SEND_RESPOND_VIA_MESSAGE is not for third-party apps. Removed those declarations. Other valid optional features are preserved rather than assuming no clone needs them.
- References: https://developer.android.com/reference/android/Manifest.permission ; https://developer.android.com/develop/connectivity/usb/host ; https://developer.android.com/reference/android/provider/Telephony.Sms.Intents ; https://android.googlesource.com/platform/frameworks/base/+/6c589570c44752d96f35620de271ccae7d32502d ; https://android.googlesource.com/platform/frameworks/base/+/refs/heads/o-preview/core/res/AndroidManifest.xml
- The count is source declarations, not the number of permissions granted on an installed phone. The Permissions center still reads the installed package dynamically.

## Verification plan
1. Open Settings → Permissions; inspect phone permission list and special access.
2. Grant and revoke an optional permission via Android settings; return and verify the updated state (or relaunch if Android stops the process).
3. Deny storage and return to the home screen: no automatic storage prompt on launch.
4. Install a clean test app in two Spaces; verify the shared permission list is unchanged by the number of clones. Confirm all source declarations are displayed once, including unavailable ones.
5. Test unavailable settings actions and older Android versions; verify safe fallback to app details.
6. Test on realme 12x 5G with Android's own app permission screen as the reference. Confirm camera, microphone, location and storage with owned test apps and explicit consent; no sensitive data collection.
