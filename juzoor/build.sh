#!/usr/bin/env bash
# Juzoor 5.8.0 - release wrapper.
#
# The live decompilation screen uses AndroidX RecyclerView, so the app is built
# through the Gradle module. auto-sign.sh creates/reuses the release key and
# writes release.properties before Gradle runs, which means the APK is signed
# and SecurityGuard accepts that automatically generated certificate.
# Requirements: JDK 17, Android SDK build-tools + platform android-35.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"
VERSION="5.8.0"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$ROOT/../tools/sdk}}"
OUT="$ROOT/../build/apk"
APK="$ROOT/build/outputs/apk/release/juzoor-release.apk"
FINAL="$OUT/Juzoor-v$VERSION.apk"
APKSIGNER=""
if [ -d "$SDK/build-tools" ]; then
  APKSIGNER="$(find "$SDK/build-tools" -name apksigner -type f 2>/dev/null | sort -V | tail -n1)"
fi

if [ -d "$SDK" ]; then
  export ANDROID_SDK_ROOT="$SDK"
  export ANDROID_HOME="$SDK"
fi

echo "==> release signing key"
"$ROOT/auto-sign.sh"
echo "==> gradle release"
(cd "$REPO" && ./gradlew :juzoor:assembleRelease)

[ -f "$APK" ] || { echo "release APK not found: $APK" >&2; exit 1; }
mkdir -p "$OUT"
cp "$APK" "$FINAL"

if [ -n "$APKSIGNER" ] && [ -x "$APKSIGNER" ]; then
  "$APKSIGNER" verify --print-certs "$FINAL"
else
  echo "warning: apksigner not found under $SDK/build-tools" >&2
fi

echo "==> done: $FINAL"
