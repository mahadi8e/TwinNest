# Building TwinSpace

[Project](../README.md) · [বাংলা গাইড](../Docs.md) · [Android lab](../tools/android-lab/README.md)

## Toolchain

| Component | Project setting |
| --- | --- |
| Java | JDK 21 for the Android modules |
| Gradle | 8.14.5 via the [wrapper](../gradle/wrapper/gradle-wrapper.properties) |
| Android SDK | Platform 35, Build Tools 35.0.0 and platform-tools |
| NDK | 29.0.13846066 |
| App identity | `com.twinspace.cloner`, minimum API 24 |
| Native engine | `arm64-v8a` and `armeabi-v7a` |

The [root build file](../build.gradle) defines the version and SDK levels. Check [app/build.gradle](../app/build.gradle) for output names and signing.

## Local debug build

Install the Android command-line tools, configure `ANDROID_HOME` or `local.properties` and point `JAVA_HOME` to JDK 21. From a checkout on Linux or macOS, run the following commands.

```sh
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0" "ndk;29.0.13846066"
python3 -B -m unittest discover -s tools/android-lab -v
sh ./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat :app:assembleDebug`. Find the APK in `app/build/outputs/apk/debug/`. Use a test device for debugging. Release and debug keys differ, so a debug build may fail to install over a release.

## Release checklist

1. Update `versionCode`, `versionName` and [the changelog](../CHANGELOG.md). Keep the package ID stable.
2. Run the local checks. After a source change reaches `main`, open [Build TwinSpace](https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/build.yml).
3. Download **TwinSpace-release-apk** for that commit. The [workflow](../.github/workflows/build.yml) uses the repository's signing secrets. Never commit a keystore, signing password or a decoded credentials file.
4. Check the package, version and signing certificate. The [lab script](../tools/android-lab/run.sh) pins the expected public certificate fingerprint. With Android build tools on your path, run these commands in the extracted artifact folder.

```sh
apksigner verify --verbose --print-certs TwinSpace_*_release.apk
aapt dump badging TwinSpace_*_release.apk | head -1
sha256sum TwinSpace_*_release.apk
```

5. Review both emulator jobs for the same build. The APK can compile and install while a cloned app still fails at runtime. The [lab guide](../tools/android-lab/README.md) describes the limits of these checks.

### Local release signing

The Gradle task is `:app:assembleRelease`. A maintainer can provide `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` via a private environment. Without all four variables Gradle selects the local debug keystore, which may be absent. Only distribute an APK after checking its release certificate.

## Earlier documentation

The [archived engine guide](https://github.com/mahadi8e/twinspace-app-cloner/blob/d47461f67e6edb6e4cdbcb100cf60ab85a3c3448/Docs.md) describes the earlier codebase. Some APIs differ from the current app.
