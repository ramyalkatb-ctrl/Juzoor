# Juzoor 5.7.1 — on-device signing fix

**Version:** 5.7.1 (versionCode 31) · 100% offline · root optional

## Downloads

- `Juzoor-5.7.1-release.apk` — signed release build
- `Juzoor-5.7.1-debug.apk` — debug build, installs beside the release
- `Juzoor-5.7.1-source.zip` — complete Gradle project, no signing material
- `Juzoor-5.7.1-keystore.zip` — `juzoor-release.jks`, `release.properties`, `SIGNING.md`
- `Juzoor-5.7.1-project-and-keystore.zip` — project + the same signing bundle

## Highlights

- **"Failed to sign using signer JUZOOR" fixed** — the repackager now uses
  v2/v3 by default. If v1 is enabled in Settings and the device cannot build a
  JAR signature, the same APK is retried without v1 and the original cause is
  written to the report. v2/v3 are accepted by every Android 7+ device, well
  below Juzoor's Android 8 minimum.
- **Root is not a warning** — root detection stays diagnostic and goes only to
  Logcat. It never appears in the Live Canvas and never blocks a screen. The
  Settings label is now **Root environment diagnostics**.
- **Everything from 5.7.0** — My Device scanner, free modding suite, automatic
  backups, old/new preview, DEX dry run, one-tap restore and `.jpatch`
  export/import are unchanged.

## Verify

```bash
apksigner verify --print-certs Juzoor-5.7.1-release.apk
sha256sum -c dist/SHA256SUMS.txt
```
