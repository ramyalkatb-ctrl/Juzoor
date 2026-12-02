# Juzoor V5.7.2 — security false positive fix

## 0. 5.7.2 security false positive
- [x] Frida/Xposed detected only when mapped into Juzoor, never device-wide
- [x] Removed the `/proc/net/tcp` hex-address false positive
- [x] Removed the generic `gum` / `gadget` false positives
- [x] New `InstrumentationCheck` unit tests

## 0b. 5.7.1 signing and root fixes
- [x] Repackager defaults to v2/v3 signing (v1 off on a fresh install)
- [x] Automatic v1→v2/v3 retry when a device cannot build the JAR signature
- [x] Full cause chain in signing failures
- [x] Root diagnostics written to Logcat only, never to the Live Canvas
- [x] Settings label clarified: Juzoor works with or without root

## 1. Build and artifacts
- [x] Version 5.7.2 / versionCode 32
- [x] Automatic keystore + certificate pin (`juzoor-release.jks` bundle)
- [x] Release and debug APKs at the repository root and in `dist/`
- [x] Source, keystore and project ZIPs in root + `dist/`
- [x] Stable `v5.7.2` Release tag with APK + ZIP assets
- [x] Root APK fallback when the Release API fails

## 2. My Device
- [x] Bottom-navigation Device tab
- [x] PackageManager scan without root
- [x] Search, system-app filter and refresh
- [x] Extract base APK plus every split
- [x] Apply patches bottom sheet
- [x] Advanced edit opens the conversion/project tree

## 3. Free modding and premium RE
- [x] IAP, boolean, ads, currency, spoofer and templates stay free
- [x] Signature killer, LVL, anti-cheat, emulator, version, debug, secure, cloner
- [x] Hardcore reverse-engineering engines remain Premium
- [x] Mandatory offline-modding warning, logged and resettable

## 4. Safety nets
- [x] Automatic backup before every patch
- [x] Old/new Smali preview before applying
- [x] DEX dry run before signing
- [x] Restore original screen
- [x] `.jpatch` export and import
