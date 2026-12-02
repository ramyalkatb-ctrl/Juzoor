# Juzoor 5.4.1 — Neon Horror & offline modding

**Version:** 5.4.1 (versionCode 26) · 100% offline · root allowed

## Downloads

- `Juzoor-5.4.1-release.apk` — signed release build
- `Juzoor-5.4.1-debug.apk` — debug build, installs beside the release
- `Juzoor-5.4.1-source.zip` — complete Gradle project, no signing material
- `Juzoor-5.4.1-keystore.zip` — `juzoor-release.jks`, `release.properties`, `SIGNING.md`
- `Juzoor-5.4.1-project-and-keystore.zip` — project + the same signing bundle

## Neon Horror UI

- Pitch-black wireframe tree with glowing green trunk, cyan branches, digital
  roots and circuit nodes.
- Slow 2.6 s alpha pulse, disabled together with the animation-speed setting.
- New **Neon glow background** toggle (default ON) in Settings → Interface.
  Saved to preferences, applied immediately and logged to Logcat + Live Canvas.
- Turning it off restores the existing gold emblem; the opacity slider still
  controls both backgrounds.

## Offline modding suite (Premium)

A localized “⚠️ Offline Modding Only” warning is shown before the first use,
accepted only by explicit confirmation, logged to Logcat and mirrored to the
Live Canvas. Settings can reset the warning.

1. **Deep IAP bypass scanner** — detects Google Play Billing, Unity IAP and
   Amazon IAP classes, patches void purchase callbacks and boolean checks in
   the DEX, then signs a new APK.
2. **Premium/Pro boolean auto-patcher** — forces `isPremium`, `isPro`, `isVip`
   and related boolean getters to `true` at the bytecode level.
3. **Ad & analytics nuke** — neutralizes AdMob, Facebook Ads, Unity Ads,
   AppLovin, Amazon Ads, MoPub, Firebase Analytics and other tracking methods.
4. **Game currency injector** — scans local SQLite databases and preference
   XML for coins, gems, gold, cash and similar values; each value is editable
   in a dialog before the database/XML is written back and the APK signed.
5. **Device & anti-ban spoofer** — rewrites app-level Android ID, IMEI, MEID,
   serial, advertising-ID and MAC getters to fresh random values.
6. **Smali mod templates library** — injects God Mode, unlimited ammo, coins,
   health or a no-damage `takeDamage` method into a chosen class.

Every engine copies untouched archive entries byte-for-byte, uses dexlib2 for
DEX rewriting, and signs the output with the bundled local key. The source APK
is never modified.

## Localization and logging

- All new labels, descriptions, dialogs, toasts and warnings exist in
  `values/strings.xml` and `values-ar/strings.xml` with identical keys and
  placeholders.
- RTL layouts use the existing `Ui.row`/`Ui.column` direction-aware helpers.
- Every click, toggle, template choice, scan, edit, engine start and finish is
  written with `Log.i`/`Log.e` and `LogManager`, which mirrors to the Live
  Canvas.

## Retained

- Forensic `100% Extracted (X/X)` strings, zero-warning Smali recovery, root
  support and the debug-only certificate-pin bypass.
- Automatic signing, certificate pinning, release workflow on every branch,
  root-APK fallback and GitHub Release assets.
- Dashboard → picker → options → progress → result cards; lazy project tree;
  pinch-zoom editor; 36 offline tools; full English/Arabic parity.

## Known limits

- Modding is local only: server-side receipts, remote entitlements and
  anti-cheat checks cannot be bypassed.
- Device spoofing rewrites methods defined in the APK, not Android system
  services or native SDKs.
- Currency edits persist only while the game uses its local save; a
  server-driven save can overwrite them.
- Kotlin output remains an API-level mirror; Jadx 1.5.1 is the only Java engine.
