# جذور — Juzoor 5.7.2

**أصل البذور — أوفلاين 100%. بلا إنترنت. الروت اختياري: يعمل معه أو بدونه.**
**Origin of the Seeds — 100% offline. Root optional: works with or without it.**

# [⬇️ DOWNLOAD LATEST APK ⬇️](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

[![Download Juzoor](https://img.shields.io/badge/DOWNLOAD_Juzoor_5.7.2-APK-39ff88?style=for-the-badge&logo=android&logoColor=black)](https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest)

**The APKs are in this repository right now.** These links resolve to the
branch you are viewing:

[`Juzoor-5.7.2-release.apk`](Juzoor-5.7.2-release.apk) ·
[`Juzoor-5.7.2-debug.apk`](Juzoor-5.7.2-debug.apk) ·
[`Juzoor-release.apk`](Juzoor-release.apk) ·
[`Juzoor-debug.apk`](Juzoor-debug.apk) ·
[`dist/`](dist/)

## مشروع كامل + مفتاح التوقيع — Full project + signing keystore

The latest source **with the real `juzoor-release.jks`** is downloadable as one
ZIP, next to the APKs. Both signing archives contain exactly the keystore that
signed `Juzoor-5.7.2-release.apk`:

| Download | Contents |
| --- | --- |
| [`Juzoor-5.7.2-project-and-keystore.zip`](Juzoor-5.7.2-project-and-keystore.zip) | The complete 5.7.2 project, the Gradle wrapper, the GitHub Actions workflow, `juzoor-release.jks`, a portable `release.properties` and `SIGNING.md` at the project root. Extract and run `./gradlew :juzoor:assembleRelease` or `./juzoor/package.sh`. |
| [`Juzoor-5.7.2-keystore.zip`](Juzoor-5.7.2-keystore.zip) | Only the signing bundle: `juzoor-release.jks`, `release.properties` and `SIGNING.md`. |
| [`Juzoor-5.7.2-source.zip`](Juzoor-5.7.2-source.zip) | The same project **without** signing material, if you prefer to generate a key with `./juzoor/auto-sign.sh`. |
| [`dist/Juzoor-5.7.2-source.zip`](dist/Juzoor-5.7.2-source.zip) | The same clean source ZIP inside `dist/`. |

Keystore details — alias `juzoor`, store password `juzoor2027`, key password
`juzoor2027`, PKCS#12, certificate SHA-256
`10fe3a89d76aa568fdb6ad0e3eb602cfcb03100cfc7875a59b3732a5efcaf76e`.
These are written in full inside the `SIGNING.md` included in both signing
ZIPs and in [`dist/SIGNING.md`](dist/SIGNING.md). Read the warning there before
publishing to a store: this default key is shared with the app's bundled test
key, so keep a private keystore for public distribution. `./juzoor/package.sh`
rewrites the keystore archives only while `JUZOOR_KEYSTORE` is unset. If it
points at a private key, the archives are skipped unless `--ship-keystore` is
passed explicitly. Never place a private key at the default `release.jks` path.

**Install:** open the APK on the phone and allow installation from this
source, or run:

```bash
adb install -r Juzoor-5.7.2-release.apk
```

`build.yml` publishes the fixed tag `v5.7.2` on **every branch push**, so the
release does not wait for a merge. It declares `permissions: contents: write`,
uploads both APKs and their checksums with `softprops/action-gh-release`
(GitHub CLI fallback), and commits the APKs to the repository root if the
Release API ever fails. The source and keystore ZIPs are direct root downloads
above; they are not attached to every Release. The release page is:

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

### Releases page is empty?

A GitHub Release only exists after the workflow has run once. The earlier
workflow only ran for pushes to `main`, so a branch that had not been merged
never published anything. It now runs for every branch push:

1. Once this branch is pushed, the run starts by itself. To start it by hand,
   open **Actions → Build Juzoor APK → Run workflow** and select the branch.
   When the run is green, `v5.7.2` is published with the APKs.
2. Or download the APK straight from this branch with the links above. The
   same file is at the repository root as `Juzoor-5.7.2-release.apk`.

## What is new in 5.7.2

* **Security false positive fixed** — the black “security threat” screen no
  longer appears (and no longer closes the app) when Juzoor is opened on a
  device that has Frida, an Xposed manager or a root framework installed. A
  Frida or Xposed library is treated as tampering only when it is actually
  mapped into Juzoor's own process. The old `/proc/net/tcp` probe could match
  any unrelated connection whose hex address contained `69A2` (for example
  162.105.x.x), and the generic `gum` marker matched ordinary libraries such as
  `libgumbo.so`; both are gone.
* **On-device signing fixed** — v1 JAR signing is off by default for the
  Android 8+ repackager. If it is enabled in Settings and the device cannot
  build a v1 signature, Juzoor retries with v2/v3 and reports the original
  cause instead of failing the patch. This fixes the
  `Failed to sign using signer "JUZOOR"` error.
* **Root is clearly optional** — root detection is written only to Logcat,
  never to the Live Canvas. The Settings entry is now
  **Root environment diagnostics**, and Juzoor works with or without root.
* **My Device scanner** — a new bottom-navigation tab lists every installed
  app and game through `PackageManager` (no root). Search by name or package,
  show or hide system apps, then open a bottom sheet with **Extract APK**
  (base + every split), **Apply patches** or **Advanced edit**.
* **Free modding suite** — all modding engines are now free. The suite adds
  signature killer, LVL bypass, local anti-cheat/SafetyNet NOP, emulator
  bypass, force-update bypass, debug-menu enabler, FLAG_SECURE bypass and app
  cloner alongside IAP, boolean, ad, currency, spoofer and template engines.
  Hardcore reverse engineering remains Premium.
* **Safety nets** — the original APK is copied to `Juzoor_Backups/` before any
  patch, the old/new Smali diff is shown and must be confirmed, every rewritten
  DEX is parsed again before signing, and **Restore original** brings a clean
  copy back with one tap.
* **Portable patches** — export the exact tool, target and diff as a `.jpatch`
  recipe and import it later or on another device.
* **Full integration** — every new action is localized in English and Arabic,
  written to Logcat and mirrored to the Live Canvas; the neon glow toggle and
  existing settings keep working.
* **Version** — V5.7.2 (versionCode 32).

## Retained from 5.2 / 5.1 / 5.0 / 4.7 / 4.6

* Automatic keystore generation, certificate pinning and the debug-only
  security bypass.
* Release pipeline with `contents: write`, a fixed version tag, GitHub Release
  assets and a root-APK fallback.
* Gold dashboard → native picker → bottom-sheet options → progress with
  Minimize → animated result cards.
* Lazy `RecyclerView` project tree (20,000+ files), pinch-to-zoom editor,
  synchronized line numbers, regex find & replace and shared-element motion.
* Editor, engine, interface and Logcat control centers; DEX string search,
  raw asset extraction, icon changer, permissions/native/size views.
* Smali string obfuscator, asset injector, Xposed module generator, native
  library patcher and resource packer.
* Jadx 1.5.1 Java decompilation, Smali/Java/Kotlin/XML highlighting, SQLite
  viewer, hex editor, APK diff, tracker remover, offline CVE table and the
  cross-platform analysers.
* Forensic `100% Extracted (X/X)` strings across DEX, native,
  `resources.arsc` and assets; zero-warning Smali recovery.
* Root, Magisk, KernelSU and `su` are allowed. A Frida server or Xposed
  manager installed elsewhere on the device is also allowed; only a debugger,
  a hooking library mapped into Juzoor, or a wrong release certificate is
  treated as tampering.

## Build and sign

Requirements: JDK 17, Android SDK build-tools 35.0.0, platform android-35.

```bash
# 1. Generate/reuse the automatic release key (juzoor-release.jks).
./juzoor/auto-sign.sh

# 2. Tests + both installable APKs.
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease

# 3. Copy the APKs, rebuild every ZIP, and write the fingerprint.
./juzoor/package.sh
```

`./juzoor/build.sh` runs the same automatic signing flow and writes
`build/apk/Juzoor-v5.7.2.apk`. `package.sh` reads the signed release APK's
certificate, checks it against the pin compiled into
`BuildConfig.SIGNING_CERT_SHA256`, and writes `dist/FINGERPRINT.txt` plus
`dist/SHA256SUMS.txt`.

GitHub Actions runs on every branch push (and on manual dispatch): it runs the
tests, creates the signing key when no secret is configured, builds **debug and
release**, verifies both signatures, uploads the artifact and publishes the
`v5.7.2` Release.

## Prebuilt outputs

```
Juzoor-5.7.2-release.apk        signed release build (versionCode 32)
Juzoor-5.7.2-debug.apk          installable debug build
Juzoor-release.apk              stable one-click copy
Juzoor-debug.apk                stable one-click copy
Juzoor-5.7.2-source.zip         self-contained Gradle project (clean)
Juzoor-5.7.2-keystore.zip       juzoor-release.jks + release.properties + SIGNING.md
Juzoor-5.7.2-project-and-keystore.zip   project + signing bundle
dist/Juzoor-5.7.2-release.apk   same release build inside dist/
dist/Juzoor-5.7.2-debug.apk     same debug build inside dist/
dist/Juzoor-5.7.2-source.zip    self-contained Gradle project
dist/Juzoor-5.7.2-keystore.zip  signing bundle with juzoor-release.jks
dist/Juzoor-5.7.2-project-and-keystore.zip   project + signing bundle
dist/SIGNING.md                 keystore credentials and usage
dist/FINGERPRINT.txt            signing certificate + artifact fingerprints
dist/SHA256SUMS.txt             checksums for the packaged files
```

## Layout

```
Juzoor-5.7.2-*.apk              prebuilt APKs (tracked at the root)
Juzoor-5.7.2-*.zip              source + keystore bundles (root)
dist/                           APKs, source/keystore ZIPs and checksums
.github/workflows/build.yml     test → auto-sign → build → artifact → Release
juzoor/src/...                  activities, MVVM service, guard, engines
juzoor/src/.../engine/          Jadx, DEX, AXML, ARSC, ELF, SAST, modding, project writer
juzoor/src/.../core/            preferences, logging, certificate pin, signing key
juzoor/res/                     neon/gold Material 3 UI, English + Arabic (RTL)
juzoor/libs/                    apksig-lite + bundled Jadx/dexlib2 runtime jars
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
* Root is never blocked. A debugger, a hooking library actually mapped into
  Juzoor, or a wrong release certificate still shows the black warning screen.
  A Frida server or Xposed manager installed elsewhere on the device is not a
  threat by itself and no longer closes the app.
* Release builds are processed by R8 with a narrow keep list for the embedded
  Jadx API.

## Limitations

* Kotlin decompilation is API-level only; the Kotlin tree is a signature
  mirror, not reconstructed Kotlin source.
* CFR/Procyon are not bundled; Jadx 1.5.1 is the only Java engine.
* AAB still needs `bundletool` on a PC before it becomes an APK set.
* The resource packer copies compiled `res/` entries and a validated
  `resources.arsc`; it does not compile XML on-device (that needs aapt2).
* The modding suite is offline only. Server-side receipts, remote entitlement
  checks and anti-cheat services cannot be bypassed. Device spoofing rewrites
  app-level getters, not system services or native SDKs.
* The currency injector edits local SQLite rows and preference XML; a game that
  reloads its save from a server will overwrite those values.
* The auto-generated key is convenient for CI and local testing; replace it
  with a private production keystore before publishing to a store.
