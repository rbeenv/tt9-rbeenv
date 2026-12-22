#!/usr/bin/env bash
# Builds the test host APK with the bare SDK tools (no Gradle: takes a few seconds).
# Usage: build.sh <output.apk>
set -euo pipefail
OUT=$(realpath -m "$1")
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:?ANDROID_HOME is not set}
BT=$(ls -d "$SDK"/build-tools/*/ | grep -vE 'rc|beta' | sort -V | tail -1)
# UiAutomation.clearCache() needs API 34+
PLATFORM=$(ls -d "$SDK"/platforms/android-3[4-9]*/ | sort -V | tail -1)
W=$(mktemp -d)
trap 'rm -rf "$W"' EXIT

"$BT/aapt2" compile --dir res -o "$W/res.zip"
"$BT/aapt2" link -I "$PLATFORM/android.jar" --manifest AndroidManifest.xml --java "$W/gen" -o "$W/base.apk" "$W/res.zip"
mkdir "$W/classes"
javac -nowarn --release 17 -cp "$PLATFORM/android.jar" -d "$W/classes" $(find src "$W/gen" -name '*.java')
"$BT/d8" --min-api 26 --lib "$PLATFORM/android.jar" --output "$W" $(find "$W/classes" -name '*.class')
(cd "$W" && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 "$W/base.apk" "$W/aligned.apk"
keytool -genkeypair -keystore "$W/host.jks" -storepass android -keypass android -alias host \
	-dname CN=host -keyalg RSA -validity 365 2>/dev/null
mkdir -p "$(dirname "$OUT")"
"$BT/apksigner" sign --ks "$W/host.jks" --ks-pass pass:android --out "$OUT" "$W/aligned.apk"
ls -la "$OUT"
