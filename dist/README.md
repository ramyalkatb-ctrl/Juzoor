# dist — prebuilt Juzoor 5.0.0 outputs

Everything the user needs is here **and** at the repository root, so it is
never hidden behind a Gradle path or an ignore rule.

```
../Juzoor-5.0.0-debug.apk       versioned installable debug build
../Juzoor-debug.apk             stable one-click copy
Juzoor-5.0.0-debug.apk          same debug build inside dist/
Juzoor-debug.apk                stable copy inside dist/
Juzoor-5.0.0-source.zip         self-contained Gradle project
```

| File | What it is |
| --- | --- |
| `Juzoor-5.0.0-debug.apk` | Installable debug build, `versionCode 21` / `versionName 5.0.0`, application id `com.ramyelbanna.juzoor.debug`, signed with the Android debug key (v2 scheme). |
| `Juzoor-debug.apk` | Byte-identical stable copy of the debug build. |
| `Juzoor-5.0.0-source.zip` | Self-contained Gradle project: root build files, executable wrapper, `.github/workflows/build.yml` and the `juzoor/` module. No APKs and no signing material inside. |

```bash
# install on a device or emulator
adb install -r Juzoor-5.0.0-debug.apk

# unzip and build the source archive
unzip -q dist/Juzoor-5.0.0-source.zip -d juzoor-build
cd juzoor-build && ./gradlew :juzoor:assembleDebug
```

## Release APK

`Juzoor-5.0.0-release.apk` is written here when `release.properties` supplies
the official keystore. Without that key, an unsigned release is not installable
and a release signed with any other key is rejected by the app's pinned
certificate check.

GitHub Actions publishes a Release on every push to `main`:

```
https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest
```

The workflow attaches `Juzoor-5.0.0-debug.apk` always, and
`Juzoor-5.0.0-release.apk` when the repository signing secrets are configured.

## Regenerate

```bash
./juzoor/package.sh              # build debug + release, refresh root and dist
SKIP_BUILD=1 ./juzoor/package.sh # repackage the existing build output
```

`package.sh` writes both versioned and stable names to the repository root and
to `dist/`, then rebuilds `Juzoor-5.0.0-source.zip` with executable Unix modes
preserved.

## Checksums (SHA-256)

```
519aa978b86735600d4682926ac4c332bcbcb28b21714ef220042855d925bfd8  Juzoor-5.0.0-debug.apk
519aa978b86735600d4682926ac4c332bcbcb28b21714ef220042855d925bfd8  Juzoor-debug.apk
d6e501dc9bd69e063e16c226460240b414a841a8b0b153f5b301e1b5aec35cb5  Juzoor-5.0.0-source.zip
```

Compare with:

```bash
sha256sum Juzoor-5.0.0-debug.apk dist/Juzoor-5.0.0-debug.apk \
          dist/Juzoor-5.0.0-source.zip
```
