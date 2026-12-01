#!/usr/bin/env bash
# Build the Juzoor APKs and a clean, self-contained source ZIP into <repo>/dist.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"
DIST="$REPO/dist"
STAGE="$(mktemp -d "${TMPDIR:-/tmp}/juzoor-source.XXXXXX")"
VERSION="5.2.0"
CERT_SHA256=""
CERT_SHA1=""
APKSIGNER=""

sha256_file() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    openssl dgst -sha256 "$1" | awk '{print $NF}'
  fi
}

find_apksigner() {
  if command -v apksigner >/dev/null 2>&1; then
    command -v apksigner
    return 0
  fi
  local sdk candidate
  for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Android/Sdk" "$HOME/Library/Android/sdk"; do
    [ -n "$sdk" ] && [ -d "$sdk/build-tools" ] || continue
    candidate="$(find "$sdk/build-tools" -type f -name apksigner 2>/dev/null | sort -V 2>/dev/null | tail -n1)"
    [ -n "$candidate" ] || candidate="$(find "$sdk/build-tools" -type f -name apksigner 2>/dev/null | sort | tail -n1)"
    if [ -n "$candidate" ] && [ -x "$candidate" ]; then
      echo "$candidate"
      return 0
    fi
  done
  return 1
}

# 5.2.0 - release signing is automatic. auto-sign.sh generates release.jks on
# the first run and refreshes release.properties on every run, so a moved
# checkout still points at the right keystore and keeps the same identity.
"$ROOT/auto-sign.sh"

if [ "${SKIP_BUILD:-0}" != "1" ]; then
  (cd "$REPO" && ./gradlew :juzoor:assembleDebug :juzoor:assembleRelease)
fi

DEBUG_APK="$ROOT/build/outputs/apk/debug/juzoor-debug.apk"
RELEASE_APK="$ROOT/build/outputs/apk/release/juzoor-release.apk"
[ -f "$DEBUG_APK" ] || { echo "debug APK not found: $DEBUG_APK" >&2; exit 1; }
[ -f "$RELEASE_APK" ] || { echo "signed release APK not found: $RELEASE_APK" >&2; exit 1; }

# The fingerprint that was compiled into the APK must be the certificate that
# actually signed it. Read the pin from release.properties, then compare it
# with the APK signer whenever the Android build-tools are available. Run this
# before touching dist/ so a mismatched build never replaces a good one.
CERT_SHA256="$(sed -n 's/^certSha256=//p' "$REPO/release.properties" | head -n1)"
[ -n "$CERT_SHA256" ] || { echo "release.properties has no certSha256" >&2; exit 1; }
APKSIGNER="$(find_apksigner || true)"
if [ -n "$APKSIGNER" ]; then
  CERT_INFO="$("$APKSIGNER" verify --print-certs "$RELEASE_APK")"
  APK_CERT_SHA256="$(printf '%s\n' "$CERT_INFO" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | head -n1)"
  CERT_SHA1="$(printf '%s\n' "$CERT_INFO" | sed -n 's/^Signer #1 certificate SHA-1 digest: //p' | head -n1)"
  [ "$APK_CERT_SHA256" = "$CERT_SHA256" ] || {
    echo "Release APK certificate $APK_CERT_SHA256 does not match the pinned fingerprint $CERT_SHA256" >&2
    exit 1
  }
  echo "==> verified signing fingerprint: $CERT_SHA256"
else
  echo "note: apksigner is not available; skipping the APK certificate check" >&2
fi

mkdir -p "$DIST"
# 5.2.0 - both installable builds are written to the repository root and to
# dist/, with a versioned name and a stable one-click name. auto-sign.sh has
# already created the release key and compiled its fingerprint into the APK,
# so the release build is installable and accepted by SecurityGuard.
# Remove older versioned APKs so the root always shows exactly one version.
find "$REPO" -maxdepth 1 -type f -name 'Juzoor-[0-9]*.apk' \
  ! -name "Juzoor-$VERSION-*.apk" -delete
find "$DIST" -maxdepth 1 -type f -name 'Juzoor-[0-9]*.apk' \
  ! -name "Juzoor-$VERSION-*.apk" -delete
rm -f "$REPO/Juzoor-$VERSION-debug.apk" "$REPO/Juzoor-$VERSION-release.apk" \
      "$REPO/Juzoor-debug.apk" "$REPO/Juzoor-release.apk" \
      "$DIST/Juzoor-$VERSION-debug.apk" "$DIST/Juzoor-$VERSION-release.apk" \
      "$DIST/Juzoor-debug.apk" "$DIST/Juzoor-release.apk" \
      "$DIST/FINGERPRINT.txt" "$DIST/SHA256SUMS.txt"
cp "$DEBUG_APK" "$REPO/Juzoor-$VERSION-debug.apk"
cp "$DEBUG_APK" "$REPO/Juzoor-debug.apk"
cp "$DEBUG_APK" "$DIST/Juzoor-$VERSION-debug.apk"
cp "$DEBUG_APK" "$DIST/Juzoor-debug.apk"
cp "$RELEASE_APK" "$REPO/Juzoor-$VERSION-release.apk"
cp "$RELEASE_APK" "$REPO/Juzoor-release.apk"
cp "$RELEASE_APK" "$DIST/Juzoor-$VERSION-release.apk"
cp "$RELEASE_APK" "$DIST/Juzoor-release.apk"

mkdir -p "$STAGE"
cp "$REPO/build.gradle.kts" "$REPO/gradle.properties" "$REPO/gradlew" "$STAGE/"
cp "$ROOT/README.md" "$STAGE/README.md"
cp "$REPO/README.md" "$STAGE/README-repository.md"
cp -a "$REPO/gradle" "$STAGE/gradle"
if [ -d "$REPO/.github" ]; then cp -a "$REPO/.github" "$STAGE/.github"; fi
cp -a "$ROOT" "$STAGE/juzoor"
rm -rf "$STAGE/juzoor/build" "$STAGE/juzoor/dist" "$STAGE/dist" \
      "$STAGE/juzoor/.gradle" "$STAGE/juzoor/.idea"
find "$STAGE" -name '*.iml' -delete
# Never stage the release keystore or its plaintext properties, even if a
# developer keeps one inside the module directory. The bundled test key under
# res/raw is deliberately part of the module.
rm -f "$STAGE/release.keystore" "$STAGE/release.properties" \
      "$STAGE/release.jks" "$STAGE/juzoor/release.keystore" \
      "$STAGE/juzoor/release.properties" "$STAGE/juzoor/release.jks"
if find "$STAGE" \( -name '*.jks' -o -name '*.keystore' -o -name 'release.properties' \) -print -quit | grep -q .; then
  echo "Refusing to package: release signing material is still present" >&2
  exit 1
fi

cat > "$STAGE/settings.gradle.kts" <<'EOF'
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Juzoor"
include(":juzoor")
EOF

# The wrapper and the helper scripts must stay executable after extraction,
# otherwise the README's ./gradlew and ./package.sh commands fail.
chmod +x "$STAGE/gradlew" "$STAGE/juzoor/build.sh" "$STAGE/juzoor/package.sh" \
  "$STAGE/juzoor/auto-sign.sh"

# Never ship the release keystore or its plaintext credentials. The source
# archive generates its own key with juzoor/auto-sign.sh when first built.
rm -f "$DIST"/Juzoor-*-source.zip
if command -v python3 >/dev/null 2>&1; then
  # jar does not record Unix modes; zipfile.write() stores the +x bits.
  python3 - "$DIST/Juzoor-$VERSION-source.zip" "$STAGE" <<'PY'
import os
import sys
import zipfile

out, stage = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as archive:
    for base, dirs, files in os.walk(stage):
        dirs.sort()
        for name in sorted(files):
            full = os.path.join(base, name)
            archive.write(full, os.path.relpath(full, stage))
PY
else
  echo "warning: python3 not found; ./gradlew needs chmod +x after extraction" >&2
  (cd "$STAGE" && jar cfM "$DIST/Juzoor-$VERSION-source.zip" .)
fi

# A readable record of the signing identity and every packaged artifact. The
# pinned SHA-256 is the same value compiled into BuildConfig.SIGNING_CERT_SHA256.
RELEASE_HASH="$(sha256_file "$DIST/Juzoor-$VERSION-release.apk")"
DEBUG_HASH="$(sha256_file "$DIST/Juzoor-$VERSION-debug.apk")"
ZIP_HASH="$(sha256_file "$DIST/Juzoor-$VERSION-source.zip")"
{
  echo "Juzoor $VERSION signing fingerprint"
  echo
  echo "Release certificate SHA-256: $CERT_SHA256"
  if [ -n "$CERT_SHA1" ]; then echo "Release certificate SHA-1:   $CERT_SHA1"; fi
  echo
  echo "Release APK SHA-256: $RELEASE_HASH"
  echo "Debug APK SHA-256:   $DEBUG_HASH"
  echo "Source ZIP SHA-256:  $ZIP_HASH"
} > "$DIST/FINGERPRINT.txt"
{
  echo "$RELEASE_HASH  Juzoor-$VERSION-release.apk"
  echo "$RELEASE_HASH  Juzoor-release.apk"
  echo "$DEBUG_HASH  Juzoor-$VERSION-debug.apk"
  echo "$DEBUG_HASH  Juzoor-debug.apk"
  echo "$ZIP_HASH  Juzoor-$VERSION-source.zip"
} > "$DIST/SHA256SUMS.txt"

rm -rf "$STAGE"
echo "DBG:  $REPO/Juzoor-$VERSION-debug.apk"
if [ -f "$REPO/Juzoor-$VERSION-release.apk" ]; then
  echo "REL:  $REPO/Juzoor-$VERSION-release.apk"
fi
echo "DBG:  $DIST/Juzoor-$VERSION-debug.apk"
if [ -f "$DIST/Juzoor-$VERSION-release.apk" ]; then
  echo "REL:  $DIST/Juzoor-$VERSION-release.apk"
fi
echo "ZIP:  $DIST/Juzoor-$VERSION-source.zip"
