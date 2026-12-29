# Permissions and clone access audit

Scope: TwinNest UI branch, existing TwinSpace host and Bcore manifest. The application ID and all existing manifest permission declarations are unchanged.

- The application and Bcore source manifests contain 74 distinct `uses-permission` name strings (before manifest merging, OS/version filtering and dependency contributions). This is **not** 74 permissions granted. Several entries are legacy, OS-version-specific, restricted, or unrecognized on some devices. The installed package is queried dynamically rather than relying on a fixed list.
- Runtime permission state is read from Android for the host package. Foreground/background, sensor privacy, app-op and device-specific restrictions may still limit actual capability. Install-time and system-controlled permissions are shown read-only.
- All-files, overlay, usage, notification, full-screen notification, battery optimization, and VPN authorization use their corresponding platform checks and settings screens when applicable. VPN authorization does not establish that the VPN is connected.
- Each virtual application's manifest requests are enumerated by Space using the existing engine package inventory. They are compared against the installed host's declaration and permission checks. A missing host declaration is an audit finding, not a recommendation to add it. The existing engine does not provide trustworthy per-guest grant state; some virtual permission checks differ from Android's actual state. Guest permissions are not silently granted, revoked or modified by this UI.
- The host's shared Android permissions affect all Spaces. Individual guest grant/revoke is not implemented; a separate OS-enforced identity or a thoroughly audited engine-level access policy would be needed. No extra access is requested just to improve compatibility.
- Storage access is no longer prompted at every home startup; it can be managed explicitly in the center. A storage-dependent feature may fail or be limited after revocation.
- On return from Settings, the center refreshes actual state. Android may restart the host after permission revocation.

## Verification plan
1. Open Settings → Permissions; inspect phone permission list and special access.
2. Grant and revoke an optional permission via Android settings; return and verify the updated state (or relaunch if Android stops the process).
3. Deny storage and return to the home screen: no automatic storage prompt on launch.
4. Install a clean test app in two Spaces; open the inventory, inspect each manifest request and verify no guest grant claim.
5. Test unavailable settings actions and older Android versions; verify safe fallback to app details.
6. Test on realme 12x 5G with Android's own app permission screen as the reference. Confirm camera, microphone, location and storage with owned test apps and explicit consent; no sensitive data collection.
