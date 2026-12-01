# dist — prebuilt Juzoor 5.1.0 outputs

Everything the user needs is here **and** at the repository root, so it is
never hidden behind a Gradle path or an ignore rule.

```
../Juzoor-5.1.0-release.apk     signed release build
../Juzoor-5.1.0-debug.apk       installable debug build
../Juzoor-release.apk           stable one-click release copy
../Juzoor-debug.apk             stable one-click debug copy
Juzoor-5.1.0-release.apk        same release build inside dist/
Juzoor-5.1.0-debug.apk          same debug build inside dist/
Juzoor-release.apk              stable release copy inside dist/
Juzoor-debug.apk                stable debug copy inside dist/
Juzoor-5.1.0-source.zip         self-contained Gradle project
```

| File | What it is |
| --- | --- |
| `Juzoor-5.1.0-release.apk` | Signed release build, `versionCode 22` / `versionName 5.1.0`, application id `com.ramyelbanna.juzoor`. v1/v2/v3 signing; certificate SHA-256 `10fe3a89d76aa568fdb6ad0e3eb602cfcb03100cfc7875a59b3732a5efcaf76e`, pinned inside the APK. |
| `Juzoor-5.1.0-debug.apk` | Installable debug build, application id `com.ramyelbanna.juzoor.debug`, signed with the Android debug key (v2). |
| `Juzoor-5.1.0-source.zip` | Self-contained Gradle project: root build files, executable wrapper, `.github/workflows/build.yml`, `auto-sign.sh` and the `juzoor/` module. No APKs and no signing material inside. |

```bash
# install the release build
adb install -r Juzoor-5.1.0-release.apk

# unzip and build the source archive
unzip -q dist/Juzoor-5.1.0-source.zip -d juzoor-build
cd juzoor-build
./juzoor/auto-sign.sh
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease
```

## Release signing

`juzoor/auto-sign.sh` generates or reuses `release.jks` (alias `juzoor`,
default password `juzoor2027`), writes `release.properties`, exports the
certificate and compiles its SHA-256 into `BuildConfig.SIGNING_CERT_SHA256`.
`SecurityGuard` accepts exactly that certificate. No manual secret is needed.

The default key derives from the app's bundled local key so successive CI
builds keep the same identity and stay upgradeable. Set `JUZOOR_KEYSTORE` to a
private keystore for public production distribution.

GitHub Actions publishes a Release on every push to `main`:

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

Both `Juzoor-5.1.0-release.apk` and `Juzoor-5.1.0-debug.apk` are attached.

## Regenerate

```bash
./juzoor/package.sh              # auto-sign, build both APKs, refresh root + dist
SKIP_BUILD=1 ./juzoor/package.sh # repackage the existing build output
```

`package.sh` writes both versioned and stable names to the repository root and
to `dist/`, then rebuilds `Juzoor-5.1.0-source.zip` with executable Unix modes
preserved.

## Checksums (SHA-256)

```
1d9a4b632a3677c560ce796e9e6d81c22f09355652604b2c3fc24b1810526be9  Juzoor-5.1.0-release.apk
1d9a4b632a3677c560ce796e9e6d81c22f09355652604b2c3fc24b1810526be9  Juzoor-release.apk
cc78ae840fa4b181b951fa8da9f45eb631812fc862e919ddb3ad9d17fb94c45e  Juzoor-5.1.0-debug.apk
cc78ae840fa4b181b951fa8da9f45eb631812fc862e919ddb3ad9d17fb94c45e  Juzoor-debug.apk
4c0e559ba26232ebd8adcc1a25d4a9f75f0272b81318883d842858ac53196c2d  Juzoor-5.1.0-source.zip
```

Compare with:

```bash
sha256sum Juzoor-5.1.0-release.apk dist/Juzoor-5.1.0-release.apk \
          Juzoor-5.1.0-debug.apk dist/Juzoor-5.1.0-debug.apk \
          dist/Juzoor-5.1.0-source.zip
```
