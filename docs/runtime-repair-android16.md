# Android 16 runtime repair — test stage

Observed on Realme 12x 5G / 4.0.10:
- 19:52 log: Android activity transaction contains `transactionItems`, but old
  hook only recognizes `mActivityCallbacks`.
- 19:55 log: Smart Tools fatal exception is in Google Ads Dynamite
  (`NullPointerException: Looper must not be null`). This establishes the
  crash location, not the underlying reason.
- Google Play Services rejected the guest package identity. No Google
  authentication, licensing, Play Integrity, signature, or permission
  enforcement bypass is added here. A rejected external service may remain
  unavailable inside the container.
- The OEM dropped log rows, and neither file records a normal permission
  request and callback. A successful hook installation is not a permission
  test.

Changes in this stage:
- Preserve long service bind flags and their boxed reflection type; avoid
  duplicate bind and permission requests after a real call fails.
- Removed legacy OEM/package-manager security exception suppression and false-success
  activity-manager fallback. Unsupported operations can now fail honestly; this
  may expose existing clone compatibility issues.
- Release the off-main application initialization waiter even when initialization
  throws. Stop services on the guest main thread and don't recreate missing
  records during unbind. Bound-only services have start ID zero. Connection
  death and repeated unbind do not create or indefinitely inflate old records.
- Recognize new transaction item lists and item activity tokens, with legacy
  fallback. A destroy-only transaction is not an error.
- Reduce noisy successful bind logs. Export separately bounded `TS_PERM`
  request, controller launch, actual framework permission query and (where
  the transaction reflection is available) actual result callback information.
  Only Android permission names and associated result codes are recorded;
  no media contents, credentials or tokens are printed by this trace.
  Existing log export remains an explicit local/user-shared action.
- Keep default target SDK 28. A debug-only migration experiment
  (`./gradlew :app:assembleDebug -PtwinnestModernPermissionTrial=true`)
  compiles with target SDK 33, since modern media and notification permission
  UX on Android 13+ differs from the legacy target. Release variants are
  disabled in this experiment. This is not an installation/update for a
  production signer; test on a clean emulator first.

## Verification

`python3 tools/check_runtime_repair.py` checks the compatibility helpers on a
JVM and relevant source invariants. Existing shared permission source checks
must also pass. Neither is a substitute for Android execution.

On a clean emulator and then the user's ARM64 device:
1. Use an owned test APK asking for camera and microphone in two Spaces.
   Verify actual Android denial/grant and actual sensor access, then revoke
   it through host Settings. Ensure no extra prompt after a real grant.
2. Try images/videos/audio/notifications with denied and granted access,
   and test actual media reads, not just the app's status labels. On Android
   14+ test selected-photo access separately. Compare target-28 and trial
   target-33 behavior; assess storage and foreground service regressions.
3. Verify service bind, unbind, repeated launches, process restart and Space
   deletion with two simultaneously active Spaces. Test Smart Tools without
   changing third-party SDK internals, and examine crash and permission traces.
4. Check idle CPU/battery, existing permissions, VPN and clone data. Report
   unresolved compatibility and do not publish before successful device tests.

No extra access is granted, no APK is published, and no production signing
or package ID is changed by this source patch.
