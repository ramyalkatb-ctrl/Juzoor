# جذور — Juzoor 5.0

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت مسموح.**
**Origin of the Seeds — 100% offline. Root allowed.**

# [⬇️ DOWNLOAD LATEST APK ⬇️](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

[![Download Juzoor](https://img.shields.io/badge/DOWNLOAD_Juzoor_5.0.0-APK-d4af37?style=for-the-badge&logo=android&logoColor=black)](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

**Direct files in this repository:** [`Juzoor-5.0.0-debug.apk`](Juzoor-5.0.0-debug.apk) · [`Juzoor-debug.apk`](Juzoor-debug.apk) · [`dist/Juzoor-5.0.0-debug.apk`](dist/Juzoor-5.0.0-debug.apk) · [`dist/Juzoor-5.0.0-source.zip`](dist/Juzoor-5.0.0-source.zip)

Every push to `main` automatically publishes a **GitHub Release** with the installable APK attached. Open the button above, or go straight to the release page:

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

The release APK (`Juzoor-5.0.0-release.apk`) is attached automatically when the repository signing secrets are configured. Without them the workflow publishes the debug APK, because an unsigned release is not installable and the app intentionally rejects a release signed with the wrong certificate.

## What is new in 5.0

* **APK you cannot miss** — versioned and stable APK names at the repository root and in `dist/`, plus a GitHub Release created on every push.
* **Honest debug security** — `BuildConfig.DEBUG` bypasses the certificate pin with `Log.w("Security", "Debug build: Security bypassed for testing")`; release builds keep the full signature/Frida/Xposed guard.
* **No fake decompilers** — CFR and Procyon are no longer offered. Jadx 1.5.1 is the only bundled offline engine and the only one shown.
* **Pre-unpacking flow** — gold home dashboard, native Android file picker, Material bottom sheet with file details and conversion switches, then full-screen progress with a working **Minimize** button.
* **Post-unpacking dashboard** — animated cards for Project Tree, Code Editor, Global Search, Export ZIP and Security Report, with the bottom navigation bar for Home, Tools, Logcat and Settings.
* **Lazy project tree** — a recycling `RecyclerView`, 100-row folder pages and long-press actions (Open, Rename, Delete, Copy path, Share). Large projects no longer inflate row views.
* **Pro code editor** — synchronized line numbers, pinch-to-zoom, Smali/Java/Kotlin/XML syntax highlighting, find & replace with optional regex, and auto-save.
* **Massive settings and tools** — editor theme (Dracula / Monokai / Solarized), auto-clear cache, log export (TXT / JSON / HTML), haptics, separate UI/editor font sizes, and the complete Free/Premium matrix from 4.7.
* **Version** — V5.0.0 (versionCode 21).

## Offline reversing engine

Juzoor turns an Android package into a navigable project: decoded manifest, decoded resources, Smali, **real Java source**, Kotlin API mirrors, native analysis, recovered strings, security findings and a buildable Gradle project — all on the device.

* APK, APK+, XAPK, APKS and APKM are expanded locally. AAB is recognised and the app explains the `bundletool` step required before an AAB can become a buildable APK.
* Forensic string extraction scans every DEX string table, every `resources.arsc` pool, every ELF/PE/Mach-O byte run and every remaining asset. No minimum length, no dedupe; the live canvas shows `100% Extracted (X/X)`.
* Smali recovery completes malformed blocks with `# [JUZOOR] Unsupported Opcode`, keeps static initializers and reports SUCCESS instead of a partial-class warning.
* Root, Magisk, KernelSU and `su` are allowed. Only a connected debugger, Frida/Xposed and a wrong release certificate are treated as tampering.
* Everything is local. The app has no `INTERNET` permission.

## Prebuilt outputs

```
Juzoor-5.0.0-debug.apk          installable debug build (versionCode 21)
Juzoor-debug.apk                stable one-click copy
dist/Juzoor-5.0.0-debug.apk     same build inside dist/
dist/Juzoor-5.0.0-release.apk   signed release (when a keystore is supplied)
dist/Juzoor-5.0.0-source.zip    self-contained Gradle project
```

`juzoor/package.sh` writes all of these. `dist/README.md` lists the checksums and rebuild commands.

## Build

Requirements: JDK 17, Android SDK build-tools 35.0.0, platform android-35.

```bash
# Unit tests + installable debug APK
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug

# Signed release (needs release.properties + a keystore)
./gradlew :juzoor:assembleRelease

# Build everything and refresh root + dist artifacts
./juzoor/package.sh
```

The release wrapper `./juzoor/build.sh` writes `build/apk/Juzoor-v5.0.0.apk`. The Gradle release writes `juzoor/build/outputs/apk/release/juzoor-release.apk`.

GitHub Actions runs tests, builds the APK, uploads it as an artifact, and publishes `https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest` on every push to `main` (pull requests only build).

## Layout

```
Juzoor-5.0.0-debug.apk             prebuilt debug APK (tracked, repository root)
Juzoor-debug.apk                   stable copy
dist/                              APKs, source ZIP and checksums
.github/workflows/build.yml        test → build → artifact → GitHub Release
juzoor/src/...                     activities, MVVM service, guard, engines
juzoor/src/.../engine/             Jadx, DEX, AXML, ARSC, ELF, SAST, project writer
juzoor/src/.../core/               preferences, logging, signing key
juzoor/res/                        gold Material 3 UI, English + Arabic (RTL)
juzoor/libs/                       apksig-lite + bundled Jadx runtime jars
juzoor/test/                       unit tests and DEX fixtures
```

## Security

* No `INTERNET` permission.
* APK output is signed locally; the Rebuild & Sign screen supports v1/v2/v3.
* `SecurityGuard` detects a connected debugger, Frida/Xposed/Riru/Zygisk and emulator fingerprints, writes the incident to the log directory and shows the red/black legal warning. The debug build bypasses pinning only for local testing.
* Release builds are processed by R8 with a narrow keep list so the embedded Jadx API keeps working.

## Limitations

* Kotlin decompilation is API-level only. Jadx outputs Java; the Kotlin tree is an editable signature mirror, not reconstructed Kotlin source.
* CFR and Procyon are not packaged because Android has no desktop JVM to run their `.jar` files; they were removed from the UI rather than shown as fake choices.
* An AAB still needs `bundletool` on a PC before conversion.
