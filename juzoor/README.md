# جذور — Juzoor 5.7.1

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت اختياري: يعمل معه أو بدونه.**
**Origin of the Seeds — 100% offline. Root optional: works with or without it.**

## ⬇️ Download

The installable APKs are at the top of the repository:

* [`Juzoor-5.7.1-release.apk`](../Juzoor-5.7.1-release.apk) — signed release, versionCode 31
* [`Juzoor-5.7.1-debug.apk`](../Juzoor-5.7.1-debug.apk) — debug build
* [`Juzoor-release.apk`](../Juzoor-release.apk) / [`Juzoor-debug.apk`](../Juzoor-debug.apk) — stable names
* [`Juzoor-5.7.1-source.zip`](../Juzoor-5.7.1-source.zip) — self-contained source
* [`Juzoor-5.7.1-keystore.zip`](../Juzoor-5.7.1-keystore.zip) — `juzoor-release.jks` + `release.properties`

GitHub Actions publishes a Release on every push:
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest

## What is new in 5.7.1

* **On-device signing fixed** — v1 JAR signing is off by default. If enabled
  and the device key provider cannot build it, Juzoor retries with v2/v3 and
  reports the original cause. Fixes `Failed to sign using signer "JUZOOR"`.
* **Root is optional** — root diagnostics go to Logcat only, never the Live
  Canvas. Juzoor works with or without root.
* **My Device scanner** — lists installed apps and games with PackageManager,
  search and system-app filter. Tap a row for Extract APK (base + splits),
  Apply patches or Advanced edit.
* **Free modding** — every modding engine is free and now includes signature
  killer, LVL bypass, anti-cheat/SafetyNet NOP, emulator bypass, force-update
  bypass, debug-menu enabler, FLAG_SECURE bypass and app cloner.
* **Safety nets** — automatic `Juzoor_Backups/` copy, old/new preview before
  every patch, DEX dry run before signing, one-tap restore and `.jpatch`
  export/import.
* **Premium RE stays locked** — transplier, deep disassembler, forensic
  strings, IL2CPP, native patcher, obfuscator and the rest are unchanged.
* **Integration** — every new string exists in English and Arabic, and every
  action reaches Logcat and the Live Canvas.
* **Version** — V5.7.1 (versionCode 31).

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

# Copy APKs and rebuild the source/keystore ZIPs in root + dist/
./package.sh
```

`build.sh` writes `../build/apk/Juzoor-v5.7.1.apk`. `package.sh` writes both
versioned and stable names to the repository root and `dist/`, rebuilds
`Juzoor-5.7.1-source.zip` with executable Unix modes preserved, writes the
`juzoor-release.jks` bundle and project-and-keystore ZIPs, and refreshes
`dist/FINGERPRINT.txt` plus `dist/SHA256SUMS.txt` after checking the signed APK
against the certificate pin. A private `JUZOOR_KEYSTORE` is never packaged
automatically; pass `--ship-keystore` only if you intend to publish that key,
and never put a private key at the default `release.jks` path.

## Layout

```
src/com/ramyelbanna/juzoor/        activities, service, queue, guard, editor
src/com/ramyelbanna/juzoor/engine/ Jadx, DEX, AXML, ARSC, ELF, SAST, modding
src/com/ramyelbanna/juzoor/core/   preferences, logging, certificate pin, signing key
res/                               neon/gold UI, English + Arabic copies
libs/                              apksig-lite + bundled Jadx/dexlib2 jars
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
  mappings and a wrong certificate. A red/black legal warning is shown and the
  incident is written to the log directory.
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
* The modding suite is offline only. Server-side receipts and anti-cheat
  services cannot be bypassed; device spoofing rewrites app-level getters only.
* The auto-generated release key is convenient for CI and testing; replace it
  with a private production keystore before publishing to a store.

Third-party components and licences are listed in `THIRD_PARTY_NOTICES.md`.

## Copyright

© 2027 رامي البنا — جميع الحقوق محفوظة.
© 2027 Ramy El-Banna — all rights reserved.
