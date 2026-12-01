# Juzoor V5.1.0 — automatic signing, control center and new tools

## 1. Build and artifacts
- [x] Version 5.1.0 / versionCode 22
- [x] `auto-sign.sh` generates/reuses `release.jks` and `release.properties`
- [x] Certificate SHA-256 compiled into `BuildConfig.SIGNING_CERT_SHA256`
- [x] Release and debug APKs at the repository root and in `dist/`
- [x] GitHub Actions signs both APKs and attaches them to every Release
- [x] README giant download button and direct file links
- [x] Source ZIP rebuilt with executable scripts

## 2. Settings
- [x] Editor font 10–24 sp, family, word wrap, line numbers, syntax
- [x] Engine threads 1–8, memory profile, temp cleanup
- [x] Animation speed, card style, logo opacity
- [x] Log auto-scroll, max lines, TXT/CSV/JSON export

## 3. New tools
- [x] Trial DEX string searcher (literal, DEX tables only)
- [x] Trial raw asset extractor with traversal protection
- [x] Premium dynamic manifest editor with real AXML patching
- [x] Premium auto-string decryptor covers Base64/Hex/XOR
- [x] Frida generator, cloner, CVE checker, APK diff and bypass retained

## 4. UI/UX
- [x] Shared-element tree → editor transition
- [x] Button ripples and card style
- [x] Full EN/AR parity for new strings
- [x] Premium log ceiling 10,000 lines

## 5. Verification
- [x] Unit tests — 81 passed
- [x] assembleDebug / assembleRelease
- [x] Release certificate pin matches the APK signature
- [x] Source ZIP extracted, tested and rebuilt
