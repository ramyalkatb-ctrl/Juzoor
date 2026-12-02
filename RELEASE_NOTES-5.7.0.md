# Juzoor 5.7.0 — My Device scanner, free modding and safety nets

**Version:** 5.7.0 (versionCode 30) · 100% offline · root allowed

## Downloads

- `Juzoor-5.7.0-release.apk` — signed release build
- `Juzoor-5.7.0-debug.apk` — debug build, installs beside the release
- `Juzoor-5.7.0-source.zip` — complete Gradle project, no signing material
- `Juzoor-5.7.0-keystore.zip` — `juzoor-release.jks`, `release.properties`, `SIGNING.md`
- `Juzoor-5.7.0-project-and-keystore.zip` — project + the same signing bundle

## Highlights

- **My Device tab** — installed apps and games with icons, versions and a
  search box. Extract the base APK and every split, apply a one-click patch or
  open the app in the project tree. No root required.
- **Free modding suite** — IAP bypass, premium boolean patcher, ad/analytics
  nuke, currency injector, device spoofer, Smali templates, signature killer,
  LVL bypass, anti-cheat NOP, emulator/update/screenshot bypass, debug menu and
  app cloner. Hardcore reverse engineering remains Premium.
- **Safety nets** — the original APK is copied to `Juzoor_Backups/` before any
  patch, the old/new Smali diff is shown first, every rewritten DEX is parsed
  again before signing, and **Restore original** returns a clean copy with one
  tap. Recipes can be exported and imported as `.jpatch`.
- **Everything connected** — EN/AR strings, Logcat and the Live Canvas cover
  every scan, selection, patch, backup, restore and setting.

## Verify

```bash
apksigner verify --print-certs Juzoor-5.7.0-release.apk
sha256sum -c dist/SHA256SUMS.txt
```
