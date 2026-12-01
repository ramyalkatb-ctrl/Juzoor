# dist — prebuilt Juzoor 4.6.0 outputs

This folder sits at the top of the repository, next to `juzoor/`. It is tracked
on purpose (`.gitignore` does not hide it), so the APK and the source archive
are always one click away after a checkout or a pull.

| File | What it is |
| --- | --- |
| `Juzoor-4.6.0-debug.apk` | Installable debug build, `versionCode 17` / `versionName 4.6.0`, application id `com.ramyelbanna.juzoor.debug`, signed with the Android debug key (v2 scheme). |
| `Juzoor-4.6.0-source.zip` | Self-contained Gradle project: root build files, wrapper with executable bits, and the `juzoor/` module. No APKs and no signing material inside. |

```bash
# install on a device or emulator
adb install -r dist/Juzoor-4.6.0-debug.apk

# unzip and build the source archive
unzip -q dist/Juzoor-4.6.0-source.zip -d juzoor-build
cd juzoor-build && ./gradlew :juzoor:assembleDebug
```

## Regenerate

```bash
./juzoor/package.sh              # build debug + release, then write dist/
SKIP_BUILD=1 ./juzoor/package.sh # repackage the existing build output
```

`package.sh` writes `Juzoor-4.6.0-debug.apk` and, when the release build output
exists, `Juzoor-4.6.0-release.apk`. The release APK is only signed when
`release.properties` points at a keystore; builds signed with any other key are
rejected by the app's pinned-certificate check and show the black warning
screen, so only the debug APK is committed here.

## Checksums (SHA-256)

```
d6aa53231a0138cb6bd241dc840588e6b37f950e1cd92fbdfda8db3e2128c745  Juzoor-4.6.0-debug.apk
b3470d5756515036df195b8729697b9189a4878018c965f6d646737a4166fe46  Juzoor-4.6.0-source.zip
```
Compare them with `sha256sum dist/*.apk dist/*.zip`.
