# جذور — Juzoor 5.1

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت مسموح.**
**Origin of the Seeds — 100% offline. Root allowed.**

# [⬇️ DOWNLOAD LATEST APK ⬇️](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

[![Download Juzoor](https://img.shields.io/badge/DOWNLOAD_Juzoor_5.1.0-APK-d4af37?style=for-the-badge&logo=android&logoColor=black)](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

**Direct files in this repository:**
[`Juzoor-5.1.0-release.apk`](Juzoor-5.1.0-release.apk) ·
[`Juzoor-5.1.0-debug.apk`](Juzoor-5.1.0-debug.apk) ·
[`Juzoor-release.apk`](Juzoor-release.apk) ·
[`Juzoor-debug.apk`](Juzoor-debug.apk) ·
[`dist/`](dist/)

Every push to `main` automatically publishes a **GitHub Release** with both signed APKs attached. The direct release page is:

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

## What is new in 5.1

* **Automatic release signing** — `juzoor/auto-sign.sh` generates/reuses `release.jks` (alias `juzoor`), writes `release.properties`, exports the certificate and compiles its SHA-256 into `BuildConfig.SIGNING_CERT_SHA256`. `SecurityGuard` accepts exactly that certificate in release builds and still blocks any other signature, Frida, Xposed or a live debugger. No repository secret is required; the default key derives from the app's bundled local key so CI builds stay upgradeable.
* **Full editor control center** — 10–24 sp font size, Monospace/Sans/Serif family, word wrap, line numbers, syntax highlighting, Dracula/Monokai/Solarized themes.
* **Engine settings** — 1–8 Jadx threads, Low/Medium/High memory profile, automatic temp cleanup.
* **Interface settings** — Off/Normal/Fast motion, Rounded/Square cards, 0–100% background logo opacity.
* **Logcat settings** — auto-scroll, 1,000/5,000/Unlimited buffer, TXT/CSV/JSON export.
* **New Trial tools** — DEX string searcher (string tables only, no regex) and a raw `assets/` extractor that preserves bytes and folders.
* **New Premium tools** — dynamic manifest editor with real AXML patching and re-signing, plus an auto-string decryptor that now handles Base64, Hex and XOR.
* **UX polish** — shared-element transition from the project tree into the editor, ripples on every button, 10,000-line Premium log ceiling, and all-new strings in English and Arabic.
* **Version** — V5.1.0 (versionCode 22).

## Retained from 5.0 / 4.7 / 4.6

* Gold home dashboard → native file picker → Material bottom-sheet options → progress with Minimize → animated result cards.
* Lazy `RecyclerView` project tree (20,000+ files) with Open, Rename, Delete, Copy path and Share.
* Jadx 1.5.1 Java decompilation, DEX batching, Smali/Java/Kotlin/XML highlighting, regex find & replace and autosave.
* Forensic `100% Extracted (X/X)` strings across DEX, native, `resources.arsc` and assets; zero-warning Smali recovery.
* Root, Magisk, KernelSU and `su` are allowed. Only a debugger, Frida/Xposed and a wrong release certificate are treated as tampering.
* Free/Premium matrix, SQLite viewer, hex editor, APK diff, tracker remover, offline CVE table, Smali→Java and the cross-platform analysers.

## Build and sign

Requirements: JDK 17, Android SDK build-tools 35.0.0, platform android-35.

```bash
# 1. Generate/reuse the automatic release key.
./juzoor/auto-sign.sh

# 2. Tests + both installable APKs.
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease

# 3. Copy the APKs and rebuild the source ZIP in root + dist/.
./juzoor/package.sh
```

`./juzoor/build.sh` runs the same automatic signing flow and writes `build/apk/Juzoor-v5.1.0.apk`.

GitHub Actions runs the tests, creates the signing key when no secret is configured, builds **debug and release**, verifies both signatures, uploads the artifact and publishes the Release.

## Prebuilt outputs

```
Juzoor-5.1.0-release.apk        signed release build (versionCode 22)
Juzoor-5.1.0-debug.apk          installable debug build
Juzoor-release.apk              stable one-click copy
Juzoor-debug.apk                stable one-click copy
dist/Juzoor-5.1.0-release.apk   same release build inside dist/
dist/Juzoor-5.1.0-debug.apk     same debug build inside dist/
dist/Juzoor-5.1.0-source.zip    self-contained Gradle project
```

## Layout

```
Juzoor-5.1.0-*.apk              prebuilt APKs (tracked at the root)
dist/                           APKs, source ZIP and checksums
.github/workflows/build.yml     test → auto-sign → build → artifact → Release
juzoor/src/...                  activities, MVVM service, guard, engines
juzoor/src/.../engine/          Jadx, DEX, AXML, ARSC, ELF, SAST, project writer
juzoor/src/.../core/            preferences, logging, certificate pin, signing key
juzoor/res/                     gold Material 3 UI, English + Arabic (RTL)
juzoor/libs/                    apksig-lite + bundled Jadx runtime jars
juzoor/auto-sign.sh             automatic keystore + certificate pin
```

## Security

* No `INTERNET` permission; every engine is offline.
* Release builds are signed with the auto-generated key and pin its SHA-256 inside `BuildConfig`. The committed default key derives from the app's bundled test key so builds stay upgradeable; point `JUZOOR_KEYSTORE` at a private keystore for public distribution.
* `BuildConfig.DEBUG` bypasses pinning with `Log.w("Security", "Debug build: Security bypassed for testing")`; release keeps the full guard.
* Root is never blocked. Debugger/Frida/Xposed/emulator checks and the black warning screen remain.
* Release builds are processed by R8 with a narrow keep list for the embedded Jadx API.

## Limitations

* Kotlin decompilation is API-level only; the Kotlin tree is a signature mirror, not reconstructed Kotlin source.
* CFR/Procyon are not bundled; Jadx 1.5.1 is the only Java engine.
* AAB still needs `bundletool` on a PC before it becomes an APK set.
* The auto-generated key is convenient for CI and local testing; replace it with a private production keystore before publishing to a store.
