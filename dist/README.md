# dist — prebuilt Juzoor 4.7.0 outputs

The installable APK sits at the **repository root**, not in this folder, so it
is the first file in the GitHub file list:

```
Juzoor-4.7.0-debug.apk          installable debug build
dist/Juzoor-4.7.0-source.zip    self-contained Gradle project
```

| File | What it is |
| --- | --- |
| `../Juzoor-4.7.0-debug.apk` | Installable debug build, `versionCode 18` / `versionName 4.7.0`, application id `com.ramyelbanna.juzoor.debug`, signed with the Android debug key (v2 scheme). |
| `Juzoor-4.7.0-source.zip` | Self-contained Gradle project: root build files, wrapper with executable bits, `.github` workflow and the `juzoor/` module. No APKs and no signing material inside. |

```bash
# install on a device or emulator
adb install -r Juzoor-4.7.0-debug.apk

# unzip and build the source archive
unzip -q dist/Juzoor-4.7.0-source.zip -d juzoor-build
cd juzoor-build && ./gradlew :juzoor:assembleDebug
```

## Regenerate

```bash
./juzoor/package.sh              # build debug + release, write root APK + dist ZIP
SKIP_BUILD=1 ./juzoor/package.sh # repackage the existing build output
```

`package.sh` writes `Juzoor-4.7.0-debug.apk` at the repository root and
`dist/Juzoor-4.7.0-source.zip`. It also copies a release APK to the root when
`release.properties` supplies the official keystore. The release is only
published by CI when the signing secrets exist; a release signed with any other
key is rejected by the app's pinned-certificate check and shows the black
warning screen.

GitHub Actions builds and uploads the debug APK on every push, and attaches the
artifacts to a Release for `v*` tags.

## Checksums (SHA-256)

```
6a2637ee133bc5e78cfbbbf313f2d0f63da8dae2b78da636c1017b552363226d  Juzoor-4.7.0-debug.apk
3c6f3cc134de0be6c7664d0aa3da605fd0cd3d4f6e9bc40c2d5fa5fb79313c87  Juzoor-4.7.0-source.zip
```

Compare the APK from the repository root and the ZIP in this folder with
`sha256sum Juzoor-4.7.0-debug.apk dist/Juzoor-4.7.0-source.zip`.
