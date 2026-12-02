# Juzoor 5.2.0 (versionCode 23)

## GitHub Releases and root fallback

* `.github/workflows/build.yml` has `permissions: contents: write` and
  publishes the fixed tag `v5.2.0` with `softprops/action-gh-release` on
  every branch push, so the download exists without waiting for a merge.
* Both `Juzoor-5.2.0-release.apk` and `Juzoor-5.2.0-debug.apk` are attached,
  the release is marked latest, and a workflow-dispatch run can publish it
  again without changing the tag.
* If the Release API fails, a follow-up step commits the APKs to the repository
  root and prints the raw download URL. The root APKs are committed in this
  branch as the immediate fallback.

## Signing

* The release certificate SHA-256 is now read from the actual keystore during
  the Gradle build and compiled into `BuildConfig.SIGNING_CERT_SHA256`, so a
  stale or missing `certSha256` in `release.properties` cannot desynchronise
  the pin.
* `package.sh` verifies the signed APK against that pin and refuses to publish
  a mismatch. CI performs the same check before creating the Release.
* `dist/FINGERPRINT.txt` records the certificate SHA-256/SHA-1 and the hashes
  of the release APK, debug APK, source ZIP, keystore ZIP and project
  archive; `dist/SHA256SUMS.txt` is the matching `sha256sum -c` manifest.
* The signing key itself is downloadable: `Juzoor-5.2.0-keystore.zip`
  contains `release.jks` (alias `juzoor`, PKCS#12), a portable
  `release.properties` and `SIGNING.md`; `Juzoor-5.2.0-project-and-keystore.zip`
  adds the same files to the complete project at its root. Both archives are
  at the repository root and in `dist/`. `package.sh` only publishes them
  while `JUZOOR_KEYSTORE` is unset (the built-in key); a private keystore is
  skipped unless `--ship-keystore` is passed explicitly.

## New Trial tools

* **APK icon changer** — extract the launcher icon, choose a custom image,
  replace every density variant (including adaptive-icon bitmap layers),
  rebuild and sign locally.
* **Permissions viewer** — every requested permission with its protection
  level and dangerous flag.
* **Native library viewer** — `.so` path, ABI, ELF machine, bitness and size.
* **APK size breakdown** — uncompressed DEX, resources, assets, native
  libraries, metadata and other bytes, rendered as a donut chart.

## New Premium tools

* **Smali string obfuscator** — encrypts `const-string` literals with a
  single-byte XOR and injects `Lcom/juzoor/obf/StringVault;`. It rewrites the
  destination register in place, so `.registers` methods keep their parameter
  layout. Output is a rebuildable Smali project ZIP.
* **Asset injector** — add or replace a file under `assets/`, validate the
  path, rebuild and sign.
* **Xposed module generator** — buildable LSPosed/Xposed project that hooks
  constructors of target classes discovered in the DEX string pool.
* **Native library patcher** — replace bytes in a named `.so` at a decimal or
  hex offset, rebuild and sign.
* **Resource packer** — pack modified `res/` files and a validated
  `resources.arsc` from a replacement ZIP into a signed APK.

## Settings and UI

* Code-theme chooser adds **Midnight Blue** to Dracula, Monokai and Solarized.
* Existing export-path, auto-cleanup-temp and haptic-feedback settings remain.
* Every new label is localized in English and Arabic; both resource files have
  full key parity.

## Verification

* 88 unit tests passed, including replacement-entry signing, native ELF
  parsing, size categories, Smali transform/assembly checks and EN/AR
  resource key/placeholder parity.
* `assembleDebug` and `assembleRelease` succeeded.
* Release certificate SHA-256 matches `BuildConfig.SIGNING_CERT_SHA256`;
  v2/v3 signatures verify.
* The source ZIP is extracted and rebuilt before release.
