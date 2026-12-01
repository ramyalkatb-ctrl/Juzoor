# Juzoor V5.0.0 — Artifacts, UX flows, editor and project tree

## 1. Artifacts and repository
- [x] Debug APK at the repository root (versioned + stable name)
- [x] Debug and signed release APKs in `dist/` when available
- [x] `.gitignore` keeps APKs and `dist/`
- [x] GitHub Actions builds, publishes a Release on every push and attaches APKs
- [x] README giant download button and exact release URL

## 2. Security and decompilers
- [x] `BuildConfig.DEBUG` bypass with warning log; release stays strict
- [x] Root allowed
- [x] CFR/Procyon removed from the UI; Jadx 1.5.1 is the only engine shown

## 3. Professional flows
- [x] Home dashboard with gold emblem and native Select APK picker
- [x] Bottom-sheet file details and conversion options
- [x] Full-screen progress with Minimize and a Home running card
- [x] Success dashboard grid with real actions
- [x] Bottom navigation on post-unpack screens

## 4. Project tree and editor
- [x] Lazy RecyclerView project tree with 100-row pages
- [x] Long-press Open, Rename, Delete, Copy path, Share
- [x] Line-number gutter and pinch-to-zoom
- [x] Smali/Java/Kotlin/XML syntax highlighting
- [x] Regex find & replace
- [x] Auto-save and save logging

## 5. Localization, settings and tools
- [x] EN/AR parity for every new string
- [x] Editor theme, auto-clear cache, log export, haptics, UI/editor font sizes
- [x] Free and Premium feature matrix retained
- [x] All actions logged to Logcat and the in-app log

## 6. Verification
- [x] Unit tests — 74 passed
- [x] assembleDebug / assembleRelease
- [x] package.sh and checksums; source ZIP rebuilt and verified
