# Juzoor 5.0.0 (versionCode 21)

## Artifacts

* `Juzoor-5.0.0-debug.apk` and `Juzoor-debug.apk` at the repository root.
* `dist/Juzoor-5.0.0-debug.apk`, `dist/Juzoor-debug.apk`, and the source ZIP.
* `Juzoor-5.0.0-release.apk` is added to `dist/` and the GitHub Release when a
  keystore is supplied through `release.properties` or the CI signing secrets.
* Every push to `main` publishes
  https://github.com/ramyalkatb-ctrl/Juzoor/releases/latest

## Highlights

* Debug build bypasses signature pinning with
  `Log.w("Security", "Debug build: Security bypassed for testing")`.
  Release builds keep the debugger/Frida/Xposed/certificate guard.
* CFR and Procyon were removed from Settings. Jadx 1.5.1 is the only bundled
  and advertised Java decompiler.
* Home dashboard with gold emblem and native **Select APK** picker.
* Material bottom sheet with file details and conversion options.
* Full-screen progress canvas with a working **Minimize** button; Home shows
  the running conversion card.
* Success dashboard cards: Project Tree, Code Editor, Global Search, Export ZIP,
  Security Report and Assets.
* Lazy `RecyclerView` project tree with 100-row pages and long-press actions:
  Open, Rename, Delete, Copy path, Share.
* Code editor with a synchronized line-number gutter, pinch-to-zoom,
  Smali/Java/Kotlin/XML highlighting, regex find & replace and auto-save.
* Bottom navigation on Home, Tools, Result and Settings.

## Verification

* `./gradlew :juzoor:testDebugUnitTest` — all unit tests pass.
* `./gradlew :juzoor:assembleDebug :juzoor:assembleRelease` — both build.
* `juzoor/package.sh` refreshes the root and `dist/` APKs and the source ZIP.
* English and Arabic resources stay at full parity.
