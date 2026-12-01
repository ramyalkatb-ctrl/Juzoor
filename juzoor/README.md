# جذور — Juzoor 5.1

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت مسموح.**
**Origin of the Seeds — 100% offline. Root allowed.**

## ⬇️ Download

The installable APKs are at the top of the repository:

* [`Juzoor-5.1.0-release.apk`](../Juzoor-5.1.0-release.apk) — signed release, versionCode 22
* [`Juzoor-5.1.0-debug.apk`](../Juzoor-5.1.0-debug.apk) — debug build
* [`Juzoor-release.apk`](../Juzoor-release.apk) / [`Juzoor-debug.apk`](../Juzoor-debug.apk) — stable names
* [`dist/Juzoor-5.1.0-source.zip`](../dist/Juzoor-5.1.0-source.zip) — self-contained source

GitHub Actions publishes a Release on every push:
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest

## What is new in 5.1

* **Automatic signing** — `auto-sign.sh` creates/reuses `release.jks`, writes
  `release.properties` and compiles the certificate SHA-256 into the APK.
  `SecurityGuard` accepts exactly that certificate; any other release
  signature, Frida/Xposed or a live debugger is still blocked.
* **Editor control center** — 10–24 sp font size, Monospace/Sans/Serif, word
  wrap, line numbers, syntax highlighting and the three code palettes.
* **Engine control center** — 1–8 Jadx threads, Low/Medium/High memory profile
  and automatic temp cleanup.
* **Interface control center** — Off/Normal/Fast motion, Rounded/Square cards
  and 0–100% background logo opacity.
* **Logcat control center** — auto-scroll, 1,000/5,000/Unlimited buffer and
  TXT/CSV/JSON export.
* **New Trial tools** — DEX string searcher and raw `assets/` extractor.
* **New Premium tools** — dynamic manifest editor (real AXML patch + re-sign)
  and an auto-string decryptor covering Base64, Hex and XOR.
* **UX** — shared-element tree → editor transition, button ripples, 10,000-line
  Premium log ceiling, full English/Arabic parity.
* **Version** — V5.1.0 (versionCode 22).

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

`build.sh` writes `../build/apk/Juzoor-v5.1.0.apk`. `package.sh` writes both
versioned and stable names to the repository root and `dist/`, then rebuilds
`dist/Juzoor-5.1.0-source.zip` with executable Unix modes preserved.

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
* Release APKs are signed automatically and pin their own certificate SHA-256.
  The default key derives from the app's bundled local key; set
  `JUZOOR_KEYSTORE` to a private keystore for public distribution.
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
