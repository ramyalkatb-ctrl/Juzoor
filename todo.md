# Juzoor V4.6.0 — Forensic Strings, Zero-Warning Smali, Root Allowed

## 1. Core
- [x] Bump version to 4.6.0 / versionCode 17 (gradle, manifest, Prefs, generator)
- [x] `StringExtractor` unlimited forensic stream (no min length, no dedupe)
- [x] `NativeStrings` duplicate-preserving extraction
- [x] `ResourceTable.writeStrings` direct resources.arsc pool dump
- [x] `ForensicStrings` all-file deep pass (assets, binaries, unknown files)
- [x] Live Canvas `100% Extracted (X/X)` counter
- [x] `DexDisassembler` JUZOOR fallback, no WARN, label bounds, static values

## 2. Security
- [x] Root never blocks; setting only silences the diagnostic log
- [x] Frida / Xposed / debugger / emulator / signature checks retained

## 3. Settings & localization
- [x] Forensic deep scan toggle (Premium-gated)
- [x] values/ + values-ar/ parity (782 / 782)
- [x] Logcat + live log for every new toggle

## 4. Verification
- [x] Unit tests (56)
- [x] assembleDebug
- [x] assembleRelease
