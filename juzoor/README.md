# جذور — Juzoor 5.2

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت مسموح.**
**Origin of the Seeds — 100% offline. Root allowed.**

## ⬇️ Download

The installable APKs are at the top of the repository:

* [`Juzoor-5.2.0-release.apk`](../Juzoor-5.2.0-release.apk) — signed release, versionCode 23
* [`Juzoor-5.2.0-debug.apk`](../Juzoor-5.2.0-debug.apk) — debug build
* [`Juzoor-release.apk`](../Juzoor-release.apk) / [`Juzoor-debug.apk`](../Juzoor-debug.apk) — stable names
* [`dist/Juzoor-5.2.0-source.zip`](../dist/Juzoor-5.2.0-source.zip) — self-contained source

GitHub Actions publishes a Release on every push:
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest

## What is new in 5.2

* **Release pipeline** — `.github/workflows/build.yml` uses
  `permissions: contents: write`, publishes the stable `v5.2.0` tag with
  `softprops/action-gh-release`, attaches both APKs and commits them to the
  repository root if the Release API fails.
* **New Trial tools** — APK icon changer, permissions viewer, native-library
  viewer and an uncompressed-size donut chart.
* **New Premium tools** — Smali string obfuscator (encrypts literals and injects
  a Smali decoder), asset injector, Xposed module generator, native `.so`
  hex patcher and resource packer. Every APK writer re-signs locally.
* **Settings** — the code-theme chooser adds **Midnight Blue** to Dracula,
  Monokai and Solarized. Export path, temp cleanup and haptics remain.
* **Retained** — automatic signing, editor/engine/UI/Logcat control centers,
  DEX string search, raw asset extraction and the 5.0 flow.
* **Version** — V5.2.0 (versionCode 23).

## Engine

Juzoor turns an Android package into a navigable project: decoded manifest,
decoded resources, Smali, real Java source, Kotlin API mirrors, native
analysis, recovered strings, security findings and a buildable Gradle project —
all on the device.

* APK, APK+, XAPK, APKS and APKM are expanded locally. AAB is recognised and
  the app explains the `bundletool` step required before an AAB becomes a
  buildable APK.
* Forensic string extraction scans every DEX string table, every
  `resources.arsc` pool, every ELF/PE/Mach-O byte run and every remaining
  asset. No minimum length, no dedupe; the live canvas shows
  `100% Extracted (X/X)`.
* Smali recovery completes malformed blocks with
  `# [JUZOOR] Unsupported Opcode`, keeps static initializers and reports
  SUCCESS instead of a partial-class warning.
* Root, Magisk, KernelSU and `su` are allowed. A connected debugger,
  Frida/Xposed and a wrong release certificate remain tampering.
* Everything is local. The app has no `INTERNET` permission.

## Build

Requirements: JDK 17, Android SDK build-tools 35.0.0, platform android-35.

```bash
# Automatic keystore + certificate pin
./auto-sign.sh

# Tests + installable debug and signed release APKs
cd .. && ./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease

# Copy APKs and rebuild the source ZIP in root + dist/
./package.sh
```

`build.sh` writes `../build/apk/Juzoor-v5.2.0.apk`. `package.sh` writes both
versioned and stable names to the repository root and `dist/`, rebuilds
`dist/Juzoor-5.2.0-source.zip` with executable Unix modes preserved, writes the
keystore and project-and-keystore ZIPs, and refreshes `dist/FINGERPRINT.txt`
plus `dist/SHA256SUMS.txt` after checking the signed APK against the
certificate pin. A private `JUZOOR_KEYSTORE` is never packaged automatically;
pass `--ship-keystore` only if you intend to publish that key, and never put a
private key at the default `release.jks` path.

## Layout

```
src/com/ramyelbanna/juzoor/        activities, service, queue, guard, editor
src/com/ramyelbanna/juzoor/engine/ Jadx, DEX, AXML, ARSC, ELF, SAST, project writer
src/com/ramyelbanna/juzoor/core/   preferences, logging, certificate pin, signing key
res/                               gold premium UI, English + Arabic copies
libs/                              apksig-lite + bundled Jadx runtime jars
test/resources/                    DEX decompiler regression fixtures
auto-sign.sh                       automatic keystore + certificate pin
```

## Security

* No `INTERNET` permission.
* Release APKs are signed automatically. The build reads the certificate
  SHA-256 from the actual keystore, compiles it into
  `BuildConfig.SIGNING_CERT_SHA256`, and `package.sh` refuses an APK whose
  signer does not match. The default key derives from the app's bundled local
  key; set `JUZOOR_KEYSTORE` to a private keystore for public distribution.
* `SecurityGuard` detects a connected debugger, Frida/Xposed/Riru/Zygisk
  mappings, emulator fingerprints and a wrong certificate. A red/black legal
  warning is shown and the incident is written to the log directory.
* `BuildConfig.DEBUG` skips signature pinning with a warning log; release
  builds keep the full guard.
* Release builds are processed by R8 with a narrow keep list for the embedded
  Jadx API.

## Limitations

* Kotlin decompilation is API-level only. Jadx outputs Java; the Kotlin tree is
  an editable signature mirror, not reconstructed Kotlin source.
* Dart snapshot extraction is a static string recovery pass, not a Dart
  decompiler.
* AAB is expanded only after conversion to an APK set with `bundletool`.
* UPX payloads are decompressed but not relinked; LZMA-compressed UPX blocks
  are recognised but not decompressed on-device.
* The auto-generated release key is convenient for CI and testing; replace it
  with a private production keystore before publishing to a store.

Third-party components and licences are listed in `THIRD_PARTY_NOTICES.md`.

## Copyright

© 2027 رامي البنا — جميع الحقوق محفوظة.
© 2027 Ramy El-Banna — all rights reserved.
