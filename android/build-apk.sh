#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK is required}}"
PLATFORM="$SDK/platforms/android-35/android.jar"
TOOLS="$SDK/build-tools/35.0.0"
OUT="$ROOT/android/build"
rm -rf "$OUT"
mkdir -p "$OUT/assets" "$OUT/classes" "$OUT/dex"
python3 "$ROOT/android/prepare_assets.py" "$ROOT" "$OUT/assets"
"$TOOLS/aapt2" compile --dir "$ROOT/android/res" -o "$OUT/resources.zip"
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest "$ROOT/android/AndroidManifest.xml" -A "$OUT/assets" -o "$OUT/unsigned.apk" "$OUT/resources.zip"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$PLATFORM" -d "$OUT/classes" "$ROOT/android/src/com/klardeutsch/app/MainActivity.java"
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --lib "$PLATFORM" --min-api 23 --output "$OUT/dex" "$OUT/classes.jar"
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex)
"$TOOLS/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
keytool -genkeypair -keystore "$OUT/temporary-signing.jks" -storepass android -keypass android \
  -alias klardeutsch -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=KlarDeutsch Android Build"
"$TOOLS/apksigner" sign --ks "$OUT/temporary-signing.jks" --ks-key-alias klardeutsch \
  --ks-pass pass:android --key-pass pass:android --out "$OUT/KlarDeutsch.apk" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose "$OUT/KlarDeutsch.apk"
"$TOOLS/aapt2" dump badging "$OUT/KlarDeutsch.apk"
rm -f "$OUT/temporary-signing.jks"
