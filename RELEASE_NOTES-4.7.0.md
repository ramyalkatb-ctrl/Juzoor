# Juzoor 4.7.0 (versionCode 18)

## Repository

* `Juzoor-4.7.0-debug.apk` is committed at the repository root.
* `.gitignore` explicitly keeps `Juzoor-*.apk` and `dist/`.
* GitHub Actions (`android.yml`) runs the unit tests, builds the debug APK on
  every push/PR, uploads it as an artifact, and attaches the APK to a GitHub
  Release for `v*` tags. A signed release is produced when the keystore secrets
  are configured.

## Settings

* Code-editor theme: Dracula, Monokai or Solarized.
* Auto-clear cache when the last screen closes (skipped during a conversion).
* Default decompiler preference (Jadx is bundled; CFR/Procyon fall back).
* Log export format: TXT, JSON or HTML.
* Haptic feedback toggle.
* Separate UI and code-editor font-size sliders.

## Free tools

Basic signature verifier, raw manifest viewer, exact string search, launcher
icon extractor, app-info dashboard with ABIs, and an MD5-only generator.

## Premium tools

Streaming hex editor with search, `.bak` backup and byte patching; SQLite
viewer; SDK tracker remover; native Smali→Java transpiler; Frida hook
skeletons; and ProGuard `mapping.txt` sidecar support.

## Verification

* `./gradlew :juzoor:testDebugUnitTest`
* `./gradlew :juzoor:assembleDebug :juzoor:assembleRelease`
* Debug APK: versionCode 18 / versionName 4.7.0.
* EN/AR string parity.
