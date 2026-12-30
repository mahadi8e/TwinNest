# 4.0.11 crash follow-up (Android 16)
User-supplied 23:19 export contains Music and Smart Tools GMS
SecurityException (unknown calling package), Play Store component-state
SecurityException, and Smart Tools Google Ads null Looper. It contains no
TS_PERM lines and does not establish the cause of the permission crash.
The main buffer starts at 23:19:09 although crashes are recorded around 23:00.

Source defects corrected:
- Preserve original fatal exception and delegate to the preceding Android
  crash handler. Do not claim an uncaught dead thread has been recovered.
  Stop installing a Java exception handler as a native signal handler,
  and stop installing the stack-stripper that replaced the real handler.
- Activity start reflection now searches each declaring class once, calls
  the original instrumentation once, and preserves actual exceptions.
  Binder hook path unwraps reflection exceptions like the unhooked path.
- Record permission-controller instrumentation entry, completion or
  failure class, without writing intent contents, credentials or tokens.
  Diagnostics cannot abort the permission launch due to OEM argument
  layout differences.
- The explicit user log export retains a rolling 30-minute window across
  process restarts, with existing bounded permission and crash sections.
  No new permission, polling task, network telemetry or automatic upload.

These changes **do not** make a guest a real installed Android package,
modify the Google SDK, or override Android authorization. GMS identity
rejections, Play Store OS component-state changes and Google Ads null
Looper remain unresolved compatibility issues. The underlying permission
failure is not confirmed fixed until Android execution demonstrates real
allow/deny callbacks and access. Test with an owned app without GMS before
debugging third-party SDKs. 

## Owned permission probe
The independent test APK requests camera, photos and notifications only
when its button is pressed. It displays actual callback and self-check
results, makes no network requests and does not capture media. Install it
normally once, test the Android prompt, and add it in two TwinNest Spaces.
Compare denial, approval, re-open and host revocation. Grant only access
needed for the test. The debug host is not an update to the signed host;
never uninstall the existing host merely to test it.
CI builds the probe and uploads a test-only debug artifact; that is
compile/build verification, not a real-device test. 
