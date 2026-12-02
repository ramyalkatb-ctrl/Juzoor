#!/usr/bin/env bash
# Build the Juzoor APKs and a clean, self-contained source ZIP into <repo>/dist.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"
DIST="$REPO/dist"
STAGE="$(mktemp -d "${TMPDIR:-/tmp}/juzoor-source.XXXXXX")"
VERSION="5.9.0"
CERT_SHA256=""
CERT_SHA1=""
APKSIGNER=""
SHIP_KEYSTORE=0

for arg in "$@"; do
  case "$arg" in
    --ship-keystore) SHIP_KEYSTORE=1 ;;
    *) echo "unknown argument: $arg" >&2; exit 2 ;;
  esac
done

sha256_file() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    openssl dgst -sha256 "$1" | awk '{print $NF}'
  fi
}

# Zip a directory while keeping Unix modes (the Gradle wrapper must stay
# executable). jar is the fallback when python3 is unavailable.
zip_dir() {
  local out="$1" dir="$2"
  rm -f "$out"
  if command -v python3 >/dev/null 2>&1; then
    python3 - "$out" "$dir" <<'PY'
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
    (cd "$dir" && jar cfM "$out" .)
  fi
}

read_prop() {
  sed -n "s/^$1=//p" "$REPO/release.properties" | head -n1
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
find "$REPO" -maxdepth 1 -type f -name 'Juzoor-[0-9]*.zip' \
  ! -name "Juzoor-$VERSION-*.zip" -delete
find "$DIST" -maxdepth 1 -type f -name 'Juzoor-[0-9]*.zip' \
  ! -name "Juzoor-$VERSION-*.zip" -delete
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
      "$STAGE/release.jks" "$STAGE/juzoor-release.jks" \
      "$STAGE/juzoor/release.keystore" "$STAGE/juzoor/release.properties" \
      "$STAGE/juzoor/release.jks" "$STAGE/juzoor/juzoor-release.jks"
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

# The clean source archive never contains the release keystore or its
# plaintext credentials; the dedicated signing bundle below ships them.
rm -f "$DIST"/Juzoor-*-source.zip "$DIST"/Juzoor-*-keystore.zip \
  "$DIST"/Juzoor-*-project-and-keystore.zip
zip_dir "$DIST/Juzoor-$VERSION-source.zip" "$STAGE"
# The clean source ZIP is also a top-level download. It never contains a
# keystore, so it can be published regardless of the signing-bundle policy.
cp "$DIST/Juzoor-$VERSION-source.zip" "$REPO/"

# 5.2.0 - the signing bundle. auto-sign.sh has already created or reused
# release.jks, so ship the same key that signed the APK together with a
# portable release.properties and the exact certificate fingerprint. The
# project archive always contains this bundle at its root, which means an
# extracted copy can build a release APK that SecurityGuard accepts without
# running any extra command first.
STORE="${JUZOOR_KEYSTORE:-$REPO/release.jks}"
[ -f "$STORE" ] || { echo "release keystore not found: $STORE" >&2; exit 1; }
STORE_PASS="$(read_prop storePassword)"
KEY_ALIAS="$(read_prop keyAlias)"
KEY_PASS="$(read_prop keyPassword)"
[ -n "$STORE_PASS" ] && [ -n "$KEY_ALIAS" ] && [ -n "$KEY_PASS" ] || {
  echo "release.properties is missing the store or key credentials" >&2
  exit 1
}

# A private keystore must never be published by accident. The built-in key is
# public by design (it derives from the app's bundled test key), but a key
# supplied through JUZOOR_KEYSTORE is skipped unless --ship-keystore is passed.
SHIP_SIGNING=1
if [ "$SHIP_KEYSTORE" != "1" ] && [ -n "${JUZOOR_KEYSTORE:-}" ]; then
  SHIP_SIGNING=0
fi
if [ "$SHIP_KEYSTORE" = "1" ] && [ -n "${JUZOOR_KEYSTORE:-}" ]; then
  echo "warning: --ship-keystore publishes the keystore from JUZOOR_KEYSTORE" >&2
fi

KEYSTORE_ZIP_HASH=""
PROJECT_ZIP_HASH=""
if [ "$SHIP_SIGNING" = "1" ]; then
SIGN_STAGE="$(mktemp -d "${TMPDIR:-/tmp}/juzoor-signing.XXXXXX")"
cp "$STORE" "$SIGN_STAGE/juzoor-release.jks"
chmod 600 "$SIGN_STAGE/juzoor-release.jks"
cat > "$SIGN_STAGE/release.properties" <<PROPERTIES
storeFile=juzoor-release.jks
storePassword=$STORE_PASS
keyAlias=$KEY_ALIAS
keyPassword=$KEY_PASS
certSha256=$CERT_SHA256
PROPERTIES
cat > "$SIGN_STAGE/SIGNING.md" <<SIGNING
# Juzoor $VERSION signing keystore / مفتاح توقيع جذور

This bundle contains the exact key that signed the release APK.
هذه الحزمة تحتوي على نفس المفتاح الذي وقّع نسخة الإصدار.

| Field / الحقل | Value / القيمة |
| --- | --- |
| Keystore / ملف المفتاح | \`juzoor-release.jks\` (PKCS#12) |
| Alias / الاسم | \`$KEY_ALIAS\` |
| Store password / كلمة مخزن المفاتيح | \`$STORE_PASS\` |
| Key password / كلمة المفتاح | \`$KEY_PASS\` |
| Certificate SHA-256 / بصمة الشهادة | \`$CERT_SHA256\` |

## Use / الاستخدام

1. Extract the project archive and keep \`juzoor-release.jks\` and
   \`release.properties\` in the project root.
2. Build normally:

\`\`\`bash
./gradlew :juzoor:assembleRelease
# or, to refresh the APKs and every ZIP in dist/:
./juzoor/package.sh
\`\`\`

To sign with an existing private keystore stored elsewhere:

\`\`\`bash
JUZOOR_KEYSTORE=/secure/release.jks ./juzoor/auto-sign.sh
./gradlew :juzoor:assembleRelease
\`\`\`

## Verify / التحقق

\`\`\`bash
keytool -list -v -keystore juzoor-release.jks -storepass $STORE_PASS -alias $KEY_ALIAS
apksigner verify --print-certs Juzoor-$VERSION-release.apk
\`\`\`

## Important / مهم

The default Juzoor key is shared with the app's bundled test key so builds
stay upgradeable. Anyone who has this ZIP can sign an APK that the app's
certificate pin accepts. Generate a private keystore and point
\`JUZOOR_KEYSTORE\` at it before publishing to a store.

\`package.sh\` publishes this bundle automatically only when
\`JUZOOR_KEYSTORE\` is unset (the built-in key). When it points at a private
key the archives are skipped; pass \`--ship-keystore\` only if you really
intend to publish it. Never keep a private key at the default
\`release.jks\` path.

المفتاح الافتراضي مشترك مع مفتاح الاختبار المدمج في التطبيق حتى تظل التحديثات
قابلة للتثبيت فوق بعضها. أي شخص يملك هذه الحزمة يستطيع توقيع APK تقبله بصمة
التطبيق. أنشئ مفتاحاً خاصاً ووجّه \`JUZOOR_KEYSTORE\` إليه قبل النشر على متجر.

لا ينشر \`package.sh\` هذه الحزمة تلقائياً إلا عندما لا يتم تعيين
\`JUZOOR_KEYSTORE\` (المفتاح الافتراضي). عند توجيهه لمفتاح خاص يتم تخطي
الأرشيفات، ولا تُضمَّن إلا عند تمرير \`--ship-keystore\` صراحةً. لا تضع مفتاحاً
خاصاً في المسار الافتراضي \`release.jks\`.
SIGNING
zip_dir "$DIST/Juzoor-$VERSION-keystore.zip" "$SIGN_STAGE"
cp "$SIGN_STAGE/SIGNING.md" "$DIST/SIGNING.md"

# Full project + the same signing bundle at its root. The clean source ZIP
# above never contains signing material, so both variants are available.
cp "$SIGN_STAGE/juzoor-release.jks" "$SIGN_STAGE/release.properties" \
  "$SIGN_STAGE/SIGNING.md" "$STAGE/"
zip_dir "$DIST/Juzoor-$VERSION-project-and-keystore.zip" "$STAGE"
rm -rf "$SIGN_STAGE"

# The versioned ZIPs are also at the repository root, next to the APKs, so a
# direct raw link never points inside a nested build directory.
rm -f "$REPO"/Juzoor-*-keystore.zip "$REPO"/Juzoor-*-project-and-keystore.zip
cp "$DIST/Juzoor-$VERSION-keystore.zip" \
  "$DIST/Juzoor-$VERSION-project-and-keystore.zip" "$REPO/"
KEYSTORE_ZIP_HASH="$(sha256_file "$DIST/Juzoor-$VERSION-keystore.zip")"
PROJECT_ZIP_HASH="$(sha256_file "$DIST/Juzoor-$VERSION-project-and-keystore.zip")"
else
  # Do not leave an older bundle behind that may contain a different key.
  rm -f "$DIST"/Juzoor-*-keystore.zip "$DIST"/Juzoor-*-project-and-keystore.zip \
    "$DIST/SIGNING.md"
  rm -f "$REPO"/Juzoor-*-keystore.zip "$REPO"/Juzoor-*-project-and-keystore.zip
  echo "note: JUZOOR_KEYSTORE is set; skipping the signing bundle (pass --ship-keystore to publish it intentionally)" >&2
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
  if [ -n "$KEYSTORE_ZIP_HASH" ]; then
    echo "Keystore ZIP SHA-256: $KEYSTORE_ZIP_HASH"
    echo "Project + keystore ZIP SHA-256: $PROJECT_ZIP_HASH"
  fi
} > "$DIST/FINGERPRINT.txt"
{
  echo "$RELEASE_HASH  Juzoor-$VERSION-release.apk"
  echo "$RELEASE_HASH  Juzoor-release.apk"
  echo "$DEBUG_HASH  Juzoor-$VERSION-debug.apk"
  echo "$DEBUG_HASH  Juzoor-debug.apk"
  echo "$ZIP_HASH  Juzoor-$VERSION-source.zip"
  if [ -n "$KEYSTORE_ZIP_HASH" ]; then
    echo "$KEYSTORE_ZIP_HASH  Juzoor-$VERSION-keystore.zip"
    echo "$PROJECT_ZIP_HASH  Juzoor-$VERSION-project-and-keystore.zip"
  fi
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
echo "ZIP:  $REPO/Juzoor-$VERSION-source.zip"
if [ "$SHIP_SIGNING" = "1" ]; then
  echo "KEY:  $REPO/Juzoor-$VERSION-keystore.zip"
  echo "PROJ: $REPO/Juzoor-$VERSION-project-and-keystore.zip"
fi
