#!/usr/bin/env bash
# Build the Juzoor APKs and a clean, self-contained source ZIP into <repo>/dist.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"
DIST="$REPO/dist"
STAGE="$(mktemp -d "${TMPDIR:-/tmp}/juzoor-source.XXXXXX")"
VERSION="4.7.0"

if [ "${SKIP_BUILD:-0}" != "1" ]; then
  (cd "$REPO" && ./gradlew :juzoor:assembleDebug :juzoor:assembleRelease)
fi

DEBUG_APK="$ROOT/build/outputs/apk/debug/juzoor-debug.apk"
RELEASE_APK="$ROOT/build/outputs/apk/release/juzoor-release.apk"
[ -f "$DEBUG_APK" ] || { echo "debug APK not found: $DEBUG_APK" >&2; exit 1; }

mkdir -p "$DIST"
# The debug APK is deliberately written to the repository root, next to the
# README, so it is the first download a visitor sees. dist/ keeps the source
# archive and its checksum notes.
rm -f "$REPO/Juzoor-$VERSION-debug.apk" "$REPO/Juzoor-$VERSION-release.apk"
cp "$DEBUG_APK" "$REPO/Juzoor-$VERSION-debug.apk"
# The release APK is only named juzoor-release.apk when release.properties
# supplies a keystore; otherwise Gradle emits juzoor-release-unsigned.apk,
# which is not installable and is therefore left out of the repository.
if [ -f "$RELEASE_APK" ]; then
  cp "$RELEASE_APK" "$REPO/Juzoor-$VERSION-release.apk"
else
  echo "warning: unsigned release build (no release.properties), only the debug APK is published" >&2
fi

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
# Never stage signing material, even if a developer keeps a keystore inside
# the module directory. This restores the guarantee of the old zip -x flags.
rm -f "$STAGE/release.keystore" "$STAGE/release.properties" \
      "$STAGE/juzoor/release.keystore" "$STAGE/juzoor/release.properties"
if find "$STAGE" \( -name 'release.keystore' -o -name 'release.properties' \) -print -quit | grep -q .; then
  echo "Refusing to package: signing material is still present" >&2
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
chmod +x "$STAGE/gradlew" "$STAGE/juzoor/build.sh" "$STAGE/juzoor/package.sh"

# Never ship the release keystore or its plaintext credentials. The Gradle
# signing config is optional, so the source archive still builds unsigned.
rm -f "$DIST/Juzoor-$VERSION-source.zip"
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

rm -rf "$STAGE"
echo "APK:  $REPO/Juzoor-$VERSION-debug.apk"
if [ -f "$REPO/Juzoor-$VERSION-release.apk" ]; then
  echo "REL:  $REPO/Juzoor-$VERSION-release.apk"
fi
echo "ZIP:  $DIST/Juzoor-$VERSION-source.zip"
