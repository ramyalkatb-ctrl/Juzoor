# Juzoor 5.8.0 — free purchases & unlimited money

**Version:** 5.8.0 (versionCode 33) · 100% offline · root optional

## Downloads

- `Juzoor-5.8.0-release.apk` — signed release build
- `Juzoor-5.8.0-debug.apk` — debug build, installs beside the release
- `Juzoor-5.8.0-source.zip` — complete Gradle project, no signing material
- `Juzoor-5.8.0-keystore.zip` — `juzoor-release.jks`, `release.properties`, `SIGNING.md`
- `Juzoor-5.8.0-project-and-keystore.zip` — project + the same signing bundle

## Highlights

- **One-click free purchases** — the new **Free purchases & unlimited money**
  engine rewrites the bundled Google/Unity/Amazon/Samsung billing code so
  response codes are `OK`, purchase state is `PURCHASED`, acknowledged/ready
  checks return true, numeric prices return `0`, and local purchase/premium
  booleans return true.
- **Unlimited local currency** — coin, gem, gold, cash, money, credit, point
  and token getters return a configurable maximum (default `999999999`). The
  value is saved in Settings and can be changed before every run. Long getters
  are rewritten with a valid `const-wide` + `return-wide` pair.
- **The IAP engine now reports real purchase state** — 5.7 only flipped a few
  billing booleans and could neutralize `onPurchasesUpdated`-style callbacks
  inside billing classes. Those callbacks are now left intact; billing state,
  prices and local checks are changed instead.
- **Reachable everywhere** — the engine is the first card in the modding suite
  and the first patch in the **My Device** bottom sheet.
- **Safety nets** — automatic `Juzoor_Backups/` copy, old/new Smali preview
  before applying, DEX dry run before signing, one-tap restore and `.jpatch`
  export/import all cover the new engine.
- **Settings, Logcat and Live Canvas** — the **Patch coin/gold getters**
  toggle and the saved amount are localized in English and Arabic and logged.
- **Retained from 5.7** — false Frida security screen fix, v2/v3 signing with
  v1 fallback, optional root, Device scanner, free modding suite and the
  hardware reverse-engineering tools.

## Limitations

- Google Play's payment sheet is not intercepted. The engine rewrites local
  billing state, prices and entitlement checks; a game that verifies receipts
  or keeps its balance on a server may still refuse the unlock. Unity
  IL2CPP/native purchase code is outside the DEX patcher.

## Verify

```bash
apksigner verify --print-certs Juzoor-5.8.0-release.apk
sha256sum -c dist/SHA256SUMS.txt
```
