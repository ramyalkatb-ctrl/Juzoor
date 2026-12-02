# dist — prebuilt Juzoor 5.9.0 outputs

Everything the user needs is here **and** at the repository root, so it is
never hidden behind a Gradle path or an ignore rule.

```
../Juzoor-5.9.0-release.apk     signed release build
../Juzoor-5.9.0-debug.apk       installable debug build
../Juzoor-release.apk           stable one-click release copy
../Juzoor-debug.apk             stable one-click debug copy
Juzoor-5.9.0-release.apk        same release build inside dist/
Juzoor-5.9.0-debug.apk          same debug build inside dist/
Juzoor-release.apk              stable release copy inside dist/
Juzoor-debug.apk                stable debug copy inside dist/
Juzoor-5.9.0-source.zip         self-contained Gradle project (no signing material)
Juzoor-5.9.0-keystore.zip       juzoor-release.jks + portable release.properties + SIGNING.md
Juzoor-5.9.0-project-and-keystore.zip  full project + the same signing bundle
SIGNING.md                      keystore credentials, usage and warning
FINGERPRINT.txt                 signing certificate + artifact fingerprints
SHA256SUMS.txt                  checksums for the packaged files
```

| File | What it is |
| --- | --- |
| `Juzoor-5.9.0-release.apk` | Signed release build, `versionCode 34` / `versionName 5.9.0`, application id `com.ramyelbanna.juzoor`. v2/v3 signing; certificate SHA-256 `10fe3a89d76aa568fdb6ad0e3eb602cfcb03100cfc7875a59b3732a5efcaf76e` and SHA-1 `5d475496270c124e95459ce76bbc5605e4e82b41`, pinned inside the APK. New in 5.9.0: side-by-side installation. Juzoor analyzes a patched APK, rewrites only its package identity (manifest attributes, dotted DEX strings and the resources.arsc package header), signs it and installs it next to the original. Component class names and DEX class descriptors are preserved. Splits are signed as one set or merged when resource-free; root enables silent install and a replace-with-data-kept mode with automatic rollback. The cinematic Neon Matrix hero is included. All 5.8.0 modding and 4.6–5.7 engine work is retained. |
| `Juzoor-5.9.0-debug.apk` | Installable debug build, application id `com.ramyelbanna.juzoor.debug`, signed with the Android debug key (v2). |
| `Juzoor-5.9.0-source.zip` | Self-contained Gradle project: root build files, executable wrapper, `.github/workflows/build.yml`, `auto-sign.sh` and the `juzoor/` module. No APKs and no release keystore inside; the bundled test key used by `auto-sign.sh` and the on-device tools remains part of the module. |
| `Juzoor-5.9.0-keystore.zip` | The signing bundle: `juzoor-release.jks` (PKCS#12, alias `juzoor`, store/key password `juzoor2027`), a portable `release.properties` and `SIGNING.md`. This is the key that signed the release APK above. |
| `Juzoor-5.9.0-project-and-keystore.zip` | The same complete project as the source ZIP **plus** `juzoor-release.jks`, `release.properties` and `SIGNING.md` at its root. Extract and build a signed release immediately; the compiled certificate pin matches the shipped APK. |
| `SIGNING.md` | Keystore credentials, fingerprint, build/verify commands and the warning about using a private key for store distribution. |
| `FINGERPRINT.txt` | The release certificate SHA-256 (the value compiled into `BuildConfig.SIGNING_CERT_SHA256`), its SHA-1, and the SHA-256 of every packaged artifact. |
| `SHA256SUMS.txt` | Standard `sha256sum -c` manifest for the APKs and the source, keystore and project ZIPs. |

```bash
# install the release build
adb install -r Juzoor-5.9.0-release.apk

# unzip and build the source archive
unzip -q dist/Juzoor-5.9.0-source.zip -d juzoor-build
cd juzoor-build
./juzoor/auto-sign.sh
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease
```

## Release files and GitHub Releases

`juzoor/auto-sign.sh` generates or reuses `release.jks` (alias `juzoor`,
default password `juzoor2027`) and writes `release.properties`.
`juzoor/build.gradle.kts` reads the certificate straight from that keystore,
compiles its SHA-256 into `BuildConfig.SIGNING_CERT_SHA256`, and
`SecurityGuard` accepts exactly that certificate. `package.sh` re-checks the
signed APK against the same fingerprint before writing the files above, so a
mismatched build never reaches `dist/`. No manual secret is needed.

The default key derives from the app's bundled local key so successive CI
builds keep the same identity and stay upgradeable. Set `JUZOOR_KEYSTORE` to a
private keystore for public production distribution.

`.github/workflows/build.yml`:

* triggers on every branch push (not only `main`) and on manual dispatch, so
  the APKs are published without waiting for a merge;
* declares `permissions: contents: write`;
* publishes the fixed tag `v5.9.0` (matching `versionName`);
* uses `softprops/action-gh-release` to attach both APKs plus
  `FINGERPRINT.txt` and `SHA256SUMS.txt`, and marks the release latest, with a
  GitHub CLI fallback;
* keeps an APK artifact on every pull-request build;
* commits both APKs to the repository root if the Release API fails.

Release page after the workflow runs (available on the pull-request branch,
no merge required):

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

Immediate raw-download fallback (replace `<branch>` with the branch you are
viewing, for example the pull-request branch):

```
https://github.com/ramyalkatb-ctrl/Juzoor/raw/<branch>/Juzoor-5.9.0-release.apk
https://github.com/ramyalkatb-ctrl/Juzoor/raw/<branch>/Juzoor-5.9.0-debug.apk
```

## Regenerate

```bash
./juzoor/package.sh              # auto-sign, build both APKs, refresh root + dist
SKIP_BUILD=1 ./juzoor/package.sh # repackage the existing build output
```

`package.sh` removes older versioned APKs, writes both versioned and stable
names to the repository root and to `dist/`, rebuilds
`Juzoor-5.9.0-source.zip` with executable Unix modes preserved, writes the
keystore and project-and-keystore ZIPs, and refreshes `FINGERPRINT.txt` plus
`SHA256SUMS.txt`.

The keystore archives are written automatically only while
`JUZOOR_KEYSTORE` is unset (the built-in key). When it points at a private key
they are skipped, so the private key is never published by accident; pass
`--ship-keystore` explicitly if you really want to include it. Never put a
private key at the default `release.jks` path.

## Project and keystore downloads

The complete project and its signing key are also copied to the repository
root, so a direct raw link is never buried inside a build folder:

```
Juzoor-5.9.0-project-and-keystore.zip
Juzoor-5.9.0-keystore.zip
```

Inside the project archive, `juzoor-release.jks` and `release.properties` sit at the
root, so this is enough to build a release APK accepted by the app's
certificate pin:

```bash
unzip -q Juzoor-5.9.0-project-and-keystore.zip -d juzoor-project
cd juzoor-project
./gradlew :juzoor:assembleRelease
```

The clean `Juzoor-5.9.0-source.zip` still contains no signing material and
regenerates a key through `./juzoor/auto-sign.sh`. Read `SIGNING.md` before
publishing: the default key is shared with the app's bundled test key, so use
a private keystore for store distribution.

## Checksums and signing fingerprint

`FINGERPRINT.txt` records the release certificate SHA-256 that is compiled
into the APK, its SHA-1, and the SHA-256 of each artifact, including the
keystore and project archives. `SHA256SUMS.txt` is a standard checksum
manifest for the files in this directory:

```bash
cd dist
sha256sum -c SHA256SUMS.txt
cat FINGERPRINT.txt
```

The certificate itself can be inspected from the APK with:

```bash
apksigner verify --print-certs Juzoor-5.9.0-release.apk
```
