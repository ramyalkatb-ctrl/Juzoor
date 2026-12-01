# dist — prebuilt Juzoor 5.2.0 outputs

Everything the user needs is here **and** at the repository root, so it is
never hidden behind a Gradle path or an ignore rule.

```
../Juzoor-5.2.0-release.apk     signed release build
../Juzoor-5.2.0-debug.apk       installable debug build
../Juzoor-release.apk           stable one-click release copy
../Juzoor-debug.apk             stable one-click debug copy
Juzoor-5.2.0-release.apk        same release build inside dist/
Juzoor-5.2.0-debug.apk          same debug build inside dist/
Juzoor-release.apk              stable release copy inside dist/
Juzoor-debug.apk                stable debug copy inside dist/
Juzoor-5.2.0-source.zip         self-contained Gradle project
```

| File | What it is |
| --- | --- |
| `Juzoor-5.2.0-release.apk` | Signed release build, `versionCode 23` / `versionName 5.2.0`, application id `com.ramyelbanna.juzoor`. v2/v3 signing; certificate SHA-256 `10fe3a89d76aa568fdb6ad0e3eb602cfcb03100cfc7875a59b3732a5efcaf76e`, pinned inside the APK. |
| `Juzoor-5.2.0-debug.apk` | Installable debug build, application id `com.ramyelbanna.juzoor.debug`, signed with the Android debug key (v2). |
| `Juzoor-5.2.0-source.zip` | Self-contained Gradle project: root build files, executable wrapper, `.github/workflows/build.yml`, `auto-sign.sh` and the `juzoor/` module. No APKs and no signing material inside. |

```bash
# install the release build
adb install -r Juzoor-5.2.0-release.apk

# unzip and build the source archive
unzip -q dist/Juzoor-5.2.0-source.zip -d juzoor-build
cd juzoor-build
./juzoor/auto-sign.sh
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease
```

## Release files and GitHub Releases

`juzoor/auto-sign.sh` generates or reuses `release.jks` (alias `juzoor`,
default password `juzoor2027`), writes `release.properties`, exports the
certificate and compiles its SHA-256 into `BuildConfig.SIGNING_CERT_SHA256`.
`SecurityGuard` accepts exactly that certificate. No manual secret is needed.

The default key derives from the app's bundled local key so successive CI
builds keep the same identity and stay upgradeable. Set `JUZOOR_KEYSTORE` to a
private keystore for public production distribution.

`.github/workflows/build.yml`:

* triggers on every branch push (not only `main`) and on manual dispatch, so
  the APKs are published without waiting for a merge;
* declares `permissions: contents: write`;
* publishes the fixed tag `v5.2.0` (matching `versionName`);
* uses `softprops/action-gh-release` to attach both APKs and mark the release
  latest, with a GitHub CLI fallback;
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
https://github.com/ramyalkatb-ctrl/Juzoor/raw/<branch>/Juzoor-5.2.0-release.apk
https://github.com/ramyalkatb-ctrl/Juzoor/raw/<branch>/Juzoor-5.2.0-debug.apk
```

## Regenerate

```bash
./juzoor/package.sh              # auto-sign, build both APKs, refresh root + dist
SKIP_BUILD=1 ./juzoor/package.sh # repackage the existing build output
```

`package.sh` removes older versioned APKs, writes both versioned and stable
names to the repository root and to `dist/`, then rebuilds
`Juzoor-5.2.0-source.zip` with executable Unix modes preserved.

## Checksums (SHA-256)

```
cf47371509155a879b3ce9d5967b28e63f8e3892ee3812884012b1d9c4323be5  Juzoor-5.2.0-release.apk
cf47371509155a879b3ce9d5967b28e63f8e3892ee3812884012b1d9c4323be5  Juzoor-release.apk
7e7b7de91e575997db3c16b3aeeacc05be666856a912f3194bbcbd3d088f0e16  Juzoor-5.2.0-debug.apk
7e7b7de91e575997db3c16b3aeeacc05be666856a912f3194bbcbd3d088f0e16  Juzoor-debug.apk
da8397b291850d38771a97409ecb6a353bb28ca654a4b2622a748e4316aa719b  dist/Juzoor-5.2.0-source.zip
```

Compare with:

```bash
sha256sum Juzoor-5.2.0-release.apk dist/Juzoor-5.2.0-release.apk \
          Juzoor-5.2.0-debug.apk dist/Juzoor-5.2.0-debug.apk \
          dist/Juzoor-5.2.0-source.zip
```
