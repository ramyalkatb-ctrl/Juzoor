#!/usr/bin/env bash
# Juzoor 5.2.0 - automatic release signing.
#
# Creates release.jks (alias "juzoor", default password "juzoor2027"), writes
# release.properties and compiles the certificate fingerprint into the APK via
# BuildConfig.SIGNING_CERT_SHA256. SecurityGuard then accepts exactly the key
# that signed this build, with no manual secret configuration.
#
# The default key is imported from the app's bundled PKCS#12 test key so that
# successive CI builds keep the same signing identity and remain upgradeable.
# Set JUZOOR_KEYSTORE to a private keystore for a public production release.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/.." && pwd)"
STORE="${JUZOOR_KEYSTORE:-$REPO/release.jks}"
ALIAS="${JUZOOR_KEY_ALIAS:-juzoor}"
STORE_PASS="${JUZOOR_STORE_PASSWORD:-juzoor2027}"
KEY_PASS="${JUZOOR_KEY_PASSWORD:-$STORE_PASS}"
BUNDLED="$ROOT/res/raw/juzoor_signing.p12"
PROPS="$REPO/release.properties"
FORCE=0
for arg in "$@"; do
  case "$arg" in
    --force) FORCE=1 ;;
    --generate-only|--keystore-only) ;;
    *) echo "unknown argument: $arg" >&2; exit 2 ;;
  esac
done

if command -v keytool >/dev/null 2>&1; then
  KEYTOOL="$(command -v keytool)"
elif [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/keytool" ]; then
  KEYTOOL="$JAVA_HOME/bin/keytool"
else
  echo "keytool not found. Install JDK 17 or set JAVA_HOME." >&2
  exit 1
fi

if [ "$FORCE" = "1" ]; then
  rm -f "$STORE" "$PROPS"
fi

if [ ! -f "$STORE" ]; then
  mkdir -p "$(dirname "$STORE")"
  if [ -f "$BUNDLED" ]; then
    echo "==> generating $STORE from the bundled Juzoor signing key"
    "$KEYTOOL" -importkeystore -noprompt \
      -srckeystore "$BUNDLED" -srcstoretype PKCS12 -srcstorepass juzoor -srcalias juzoor \
      -destkeystore "$STORE" -deststoretype PKCS12 -deststorepass "$STORE_PASS" \
      -destkeypass "$KEY_PASS" -destalias "$ALIAS" >/dev/null
  else
    echo "==> generating a fresh release keystore"
    "$KEYTOOL" -genkeypair -keystore "$STORE" -storetype PKCS12 -alias "$ALIAS" \
      -keyalg RSA -keysize 2048 -validity 10950 \
      -storepass "$STORE_PASS" -keypass "$KEY_PASS" \
      -dname "CN=Ramy El-Banna, OU=Juzoor, O=Ramy El-Banna, L=Cairo, C=EG" >/dev/null
  fi
else
  echo "==> reusing $STORE"
fi

CERT_DER="$(mktemp "${TMPDIR:-/tmp}/juzoor-cert.XXXXXX")"
trap 'rm -f "$CERT_DER"' EXIT
"$KEYTOOL" -exportcert -keystore "$STORE" -storetype PKCS12 -storepass "$STORE_PASS" \
  -alias "$ALIAS" -file "$CERT_DER" >/dev/null

if command -v sha256sum >/dev/null 2>&1; then
  CERT_SHA="$(sha256sum "$CERT_DER" | awk '{print $1}')"
elif command -v shasum >/dev/null 2>&1; then
  CERT_SHA="$(shasum -a 256 "$CERT_DER" | awk '{print $1}')"
else
  CERT_SHA="$(openssl dgst -sha256 "$CERT_DER" | awk '{print $NF}')"
fi

cat > "$PROPS" <<PROPERTIES
storeFile=$STORE
storePassword=$STORE_PASS
keyAlias=$ALIAS
keyPassword=$KEY_PASS
certSha256=$CERT_SHA
PROPERTIES
chmod 600 "$PROPS" "$STORE" 2>/dev/null || true

echo "==> keystore : $STORE"
echo "==> alias    : $ALIAS"
echo "==> cert SHA : $CERT_SHA"
echo "==> properties written: $PROPS"
