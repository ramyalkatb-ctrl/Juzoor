# جذور — Juzoor 5.2

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت مسموح.**
**Origin of the Seeds — 100% offline. Root allowed.**

# [⬇️ DOWNLOAD LATEST APK ⬇️](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

[![Download Juzoor](https://img.shields.io/badge/DOWNLOAD_Juzoor_5.2.0-APK-d4af37?style=for-the-badge&logo=android&logoColor=black)](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

**The APKs are in this repository right now.** These links resolve to the
branch you are viewing:

[`Juzoor-5.2.0-release.apk`](Juzoor-5.2.0-release.apk) ·
[`Juzoor-5.2.0-debug.apk`](Juzoor-5.2.0-debug.apk) ·
[`Juzoor-release.apk`](Juzoor-release.apk) ·
[`Juzoor-debug.apk`](Juzoor-debug.apk) ·
[`dist/`](dist/)

**Install:** open the APK on the phone and allow installation from this
source, or run:

```bash
adb install -r Juzoor-5.2.0-release.apk
```

`build.yml` publishes the fixed tag `v5.2.0` on **every branch push**, so the
release does not wait for a merge. It declares
`permissions: contents: write`, uploads both APKs with
`softprops/action-gh-release` (GitHub CLI fallback), and commits the APKs to
the repository root if the Release API ever fails. The release page is:

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

### Releases page is empty?

A GitHub Release only exists after the workflow has run once. The earlier
workflow only ran for pushes to `main`, so a branch that had not been merged
never published anything. It now runs for every branch push:

1. Once this branch is pushed, the run starts by itself. To start it by
   hand, open **Actions → Build Juzoor APK → Run workflow** and select the
   branch. When the run is green, `v5.2.0` is published with the APKs.
2. Or download the APK straight from this branch with the links above. The
   same file is at the repository root as `Juzoor-5.2.0-release.apk`.

## What is new in 5.2

* **Release pipeline fixed** — the workflow now publishes the stable `v5.2.0`
  tag (not a build-number tag), uses the official release action with
  `contents: write`, attaches both APKs and marks the release latest. A
  fallback step commits the APKs to the root if the API is unavailable.
* **Trial: APK icon changer** — replace the launcher icon with a custom image,
  follow adaptive-icon XML references, repack and sign locally.
* **Trial: permissions, native-library and size tools** — a permission list
  with protection levels, `.so` ABI/ELF machine details, and a donut chart of
  DEX, resources, assets, native libraries and metadata.
* **Premium: Smali string obfuscator** — encrypts `const-string` literals and
  injects a self-contained Smali decoder class. Works with `.registers` and
  `.locals` methods without shifting parameter registers.
* **Premium: asset injector, Xposed module generator, native library patcher,
  resource packer** — all produce real local outputs, and APK writers are
  re-signed with the bundled key.
* **Settings** — the code-theme chooser now includes **Midnight Blue** next to
  Dracula, Monokai and Solarized. Export path, temp cleanup and haptics remain.
* **Version** — V5.2.0 (versionCode 23).

## Retained from 5.1 / 5.0 / 4.7 / 4.6

* Automatic keystore generation, certificate pinning and the debug-only
  security bypass.
* Gold dashboard → native picker → bottom-sheet options → progress with
  Minimize → animated result cards.
* Lazy `RecyclerView` project tree (20,000+ files), pinch-to-zoom editor,
  synchronized line numbers, regex find & replace and shared-element motion.
* Editor, engine, interface and Logcat control centers; DEX string search and
  raw asset extraction.
* Jadx 1.5.1 Java decompilation, Smali/Java/Kotlin/XML highlighting, SQLite
  viewer, hex editor, APK diff, tracker remover, offline CVE table and the
  cross-platform analysers.
* Forensic `100% Extracted (X/X)` strings across DEX, native,
  `resources.arsc` and assets; zero-warning Smali recovery.
* Root, Magisk, KernelSU and `su` are allowed. Only a debugger, Frida/Xposed
  and a wrong release certificate are treated as tampering.

## Build and sign

Requirements: JDK 17, Android SDK build-tools 35.0.0, platform android-35.

```bash
# 1. Generate/reuse the automatic release key.
./juzoor/auto-sign.sh

# 2. Tests + both installable APKs.
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease

# 3. Copy the APKs, rebuild the source ZIP, and write the fingerprint.
./juzoor/package.sh
```

`./juzoor/build.sh` runs the same automatic signing flow and writes
`build/apk/Juzoor-v5.2.0.apk`. `package.sh` reads the signed release APK's
certificate, checks it against the pin compiled into
`BuildConfig.SIGNING_CERT_SHA256`, and writes `dist/FINGERPRINT.txt` plus
`dist/SHA256SUMS.txt`.

GitHub Actions runs on every branch push (and on manual dispatch): it runs the
tests, creates the signing key when no secret is configured, builds **debug and
release**, verifies both signatures, uploads the artifact and publishes the
`v5.2.0` Release.

## Prebuilt outputs

```
Juzoor-5.2.0-release.apk        signed release build (versionCode 23)
Juzoor-5.2.0-debug.apk          installable debug build
Juzoor-release.apk              stable one-click copy
Juzoor-debug.apk                stable one-click copy
dist/Juzoor-5.2.0-release.apk   same release build inside dist/
dist/Juzoor-5.2.0-debug.apk     same debug build inside dist/
dist/Juzoor-5.2.0-source.zip    self-contained Gradle project
dist/FINGERPRINT.txt            signing certificate + artifact fingerprints
dist/SHA256SUMS.txt             checksums for the packaged files
```

## Layout

```
Juzoor-5.2.0-*.apk              prebuilt APKs (tracked at the root)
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
* Release builds are signed with the auto-generated key. The build reads the
  certificate SHA-256 from that keystore, compiles it into `BuildConfig`, and
  `package.sh` refuses to copy an APK whose signer does not match. The
  committed default key derives from the app's bundled test key so builds stay
  upgradeable; point `JUZOOR_KEYSTORE` at a private keystore for public
  distribution.
* `BuildConfig.DEBUG` bypasses pinning with
  `Log.w("Security", "Debug build: Security bypassed for testing")`; release
  keeps the full guard.
* Root is never blocked. Debugger/Frida/Xposed/emulator checks and the black
  warning screen remain.
* Release builds are processed by R8 with a narrow keep list for the embedded
  Jadx API.

## Limitations

* Kotlin decompilation is API-level only; the Kotlin tree is a signature
  mirror, not reconstructed Kotlin source.
* CFR/Procyon are not bundled; Jadx 1.5.1 is the only Java engine.
* AAB still needs `bundletool` on a PC before it becomes an APK set.
* The resource packer copies compiled `res/` entries and a validated
  `resources.arsc`; it does not compile XML on-device (that needs aapt2).
* The Smali obfuscator writes a rebuildable Smali project ZIP, not a re-signed
  DEX; rebuild it with apktool or your Smali pipeline.
* The auto-generated key is convenient for CI and local testing; replace it
  with a private production keystore before publishing to a store.
