#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK required}}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
out="$(pwd)/out"
mkdir -p "$out/classes" "$out/dex"
javac --release 8 -classpath "$jar" -d "$out/classes" src/com/twinnest/permissionprobe/ProbeActivity.java
"$bt/d8" --min-api 24 --lib "$jar" --output "$out/dex" "$out/classes/com/twinnest/permissionprobe/ProbeActivity.class"
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$out/base.apk"
(cd "$out/dex" && zip -q -j "$out/base.apk" classes.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
# Local test key only, never use the production signing key.
if [[ ! -f "$out/probe.jks" ]]; then
  keytool -genkeypair -keystore "$out/probe.jks" -storepass android -keypass android -alias probe -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=TwinNest Permission Test'
fi
"$bt/apksigner" sign --ks "$out/probe.jks" --ks-key-alias probe --ks-pass pass:android --key-pass pass:android --out "$out/TwinNest-Permission-Probe.apk" "$out/aligned.apk"
"$bt/apksigner" verify "$out/TwinNest-Permission-Probe.apk"
