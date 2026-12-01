# Juzoor 4.3.0 — Release Notes

**Owner:** Rami El-Banna · **Copyright:** © 2027 · **Package:** `com.ramyelbanna.juzoor`
**Version:** 4.3.0 (versionCode 11) · **minSdk 26 · targetSdk 34 · compileSdk 35**

## Build artifacts

| File | Size | Notes |
|---|---|---|
| `Juzoor-4.3.0-release.apk` | 2.8 MB | Signed release, R8 minified, package `com.ramyelbanna.juzoor` |
| `Juzoor-4.3.0-debug.apk` | 5.9 MB | Debug build, package `com.ramyelbanna.juzoor.debug` |

Both were produced with `./gradlew assembleRelease` / `assembleDebug` against
AGP 8.7.3, Gradle 8.9, JDK 17 and Android SDK 35.

**Signing certificate** (self-signed release key, 30-year validity):

```
CN=Rami El-Banna, OU=Juzoor, O=Juzoor, L=Cairo, C=EG
SHA-256: 05:69:BD:7E:AE:99:96:02:3B:5B:37:3E:0A:31:4B:96:AC:1F:B4:02:EB:A6:4B:3A:03:CA:10:0D:88:E4:4C:41
```

The keystore lives at `juzoor-release.jks` and the credentials are in
`release.properties` (alias `juzoor`, password `Juzoor2027`). **Replace this
key with your production keystore before publishing to Google Play** — the
credentials are intentionally visible here only so the build is reproducible.

## What's new in 4.3.0

### Licensing: Trial by default, Premium by serial

* Fresh installs always start in **Trial**. `Prefs.licensePremium()` defaults to
  `false` and no license keys are written until a valid serial is activated.
* `core/LicenseManager.java` holds **50 hardcoded serials** in
  `VALID_SERIALS` (`JUZ-PREM-XXXX-YYYY`), generated for this release.
* Activation is bound to the device: a token is computed as
  `HMAC-SHA256(SECRET, deviceId + "|" + serial)` where `deviceId` is the
  SHA-256 of `ANDROID_ID | packageName | FINGERPRINT`. The token, serial and
  device id are persisted in SharedPreferences.
* `LicenseManager.verify()` re-checks the flag, the serial set, the device id
  and the HMAC on **every** `BaseActivity.onCreate` and on
  `MainActivity.onResume`. Copying the preference file to another device
  revokes Premium automatically and logs `License tamper detected`.
* Every attempt logs either `Activation Successful — Premium unlocked` or
  `Activation Failed — <reason>` to the in-app log and to Logcat.
* `LicenseGate.require()` is the single choke point for premium features: on
  Trial it logs a warning and shows a localized upgrade dialog.

### Trial vs Premium

* **Trial** — unlimited basic unpacking (APK, APK+, AAB, XAPK), DEX → Smali,
  resource extraction, assets copy, native/string decryption, security scan,
  reports. Project generation, Java/Kotlin source trees and library analysis
  are disabled at the pipeline level in `ConversionOptions.fromPrefs()`.
* **Premium** — unlocks the full 24-tool offline toolkit screen
  (`PremiumToolsActivity`) plus project generation, source trees and library
  analysis. Everything runs offline; no network calls were added.

### Settings

* **License** section: tier chip, masked serial, activation date, serial input,
  activate/deactivate, marketing copy, WhatsApp and Telegram buttons.
* **Languages**: English / Arabic through
  `AppCompatDelegate.setApplicationLocales()`, persisted in SharedPreferences
  and applied immediately.
* **Logcat**: live logging toggle, log-level selector, clear-logs button and a
  capacity line that reads 100 lines on Trial and unlimited on Premium.
* **Contact & Support**: `@juzooor` on Telegram (`https://t.me/juzooor`) and
  WhatsApp `+201030669852`.

### Logging

`LogManager` mirrors every entry to Logcat (tag `Juzoor`) and to the live
canvas. The ring buffer is capped at **100 entries on Trial** and 4000 on
Premium; the level filter drops entries below the configured severity.

### First run and protection

* `SplashActivity` is now the launcher. It shows the gold Juzoor logo, the
  localized legal disclaimer and an **I Agree** button; the choice is stored in
  `Prefs.termsAccepted()` so the splash only appears once. It logs
  `Splash shown` and `Terms Accepted`.
* `core/SelfGuard.java` detects when Juzoor is asked to unpack **itself**
  (filename heuristics plus a scan of the binary `AndroidManifest.xml` for the
  package string in UTF-8 and UTF-16LE). `ProtectionActivity` then shows the
  black “⚠️ This application is protected. The application will close
  immediately.” screen, logs the attempt and terminates the process.

### Localization

`values/strings.xml` and `values-ar/strings.xml` now hold **605 string
resources each**, in perfect parity. No user-facing text was added as a Java
literal; every new screen, dialog, toast and log message resolves through a
string resource.

## Verification performed

* `./gradlew assembleDebug` → **BUILD SUCCESSFUL**
* `./gradlew assembleRelease` → **BUILD SUCCESSFUL**
* `aapt dump badging` → `package: com.ramyelbanna.juzoor`, versionName `4.3.0`,
  launchable activity `SplashActivity`, locale list includes `ar`.
* `apksigner verify --print-certs` → valid v1/v2/v3 signature.
* `dexdump` on `classes.dex` → **50** distinct `JUZ-PREM-` constants present.
* `aapt dump --values resources` → `protection_exit` resolves to
  “Close Application” in the default locale and “إغلاق التطبيق” in `ar`.

## Notes for the next release

* Swap the demo keystore for the Play Store upload key.
* If new premium tools are added, register them in `PremiumToolsActivity` and
  add both an English and an Arabic string; the parity check is manual.
* Serial codes are compiled into the APK by design (offline activation). If
  leaked, rotate the list and the `SECRET` in `LicenseManager`.

---

# Localization & RTL Fix Pass (4.3.0 final)

## Root cause of the language bug

`App.applyLocale()` previously only mutated the current `Configuration` and
called `getResources().updateConfiguration(...)`. That path does **not**
re-resolve resources for Activities that are already attached, and
`AppCompatDelegate.setApplicationLocales()` was never invoked at all. The
result was that switching from Arabic to English (or back) left the visible
screen in the previous language until the process was killed.

## What was changed

### 1. Two-layer locale application

* `App.applyLocale()` now calls
  `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))`
  (guarded by an equality check so it is idempotent), then also updates the
  base `Configuration` locale **and** layout direction.
* `BaseActivity`, `SecurityWarningActivity` and `ProtectionActivity` override
  `attachBaseContext(Context)` and route the base through
  `LocaleHelper.wrap(base)`, which returns
  `base.createConfigurationContext(configuration)` with the persisted locale,
  layout direction and font scale. This guarantees `getString()` returns the
  right language on the **first** frame on API 26–32, where the AppCompat
  backport does not exist.
* `android:localeConfig="@xml/locales_config"` (`en`, `ar`) is declared so the
  system per-app language picker also works on Android 13+.

### 2. Dynamic switching

`SettingsActivity` language rows call `App.setLanguage(tag)`, then show the
localized confirmation toast and call `recreate()`. `recreate()` re-runs
`attachBaseContext`, so the whole screen (including the top bar title, the
License section and the Trial/Premium badge) is rebuilt in the new language
immediately — no restart required.

### 3. Language logging

Every change emits, in `App.setLanguage()`:

```java
Log.d("Localization", "Language changed to: " + label);   // EN / AR
LogManager.i("Language changed to: " + label);
```

so the event is visible both in `logcat` under the `Localization` tag and in
the in-app Logcat screen ring buffer.

### 4. RTL correctness

* `android:supportsRtl="true"` on `<application>` (verified at line 32 of the
  manifest).
* **34** hard-coded `leftMargin` / `rightMargin` assignments across 14
  Activities were migrated to `setMarginStart(...)` / `setMarginEnd(...)`.
  A repository-wide grep for `leftMargin|rightMargin` now returns **0**.
* Two asymmetric `setPadding(left, …)` calls (`ProgressActivity`,
  `LiveCanvasActivity`) became `setPaddingRelative(...)`.
* `Ui.row()` gravity changed from `CENTER_VERTICAL` to
  `CENTER_VERTICAL | START`, and both `Ui.row()` and `Ui.column()` set
  `LAYOUT_DIRECTION_INHERIT` so nested containers mirror correctly.

### 5. Zero hardcoded strings

A full sweep of every `.java`, `.kt` and `.xml` file for `Ui.text(`, `Ui.button(`,
`setText(`, `setTitle(`, `setMessage(`, `setPositiveButton(`, `setHint(`,
`setContentDescription(` and `toast(` found 30 remaining literals. All 30 are
non-translatable by nature: empty placeholders (`""`), `"100%"`, the
`"v4.3.0 · Juzoor™"` version stamp, bullets (`"• "`), a check mark (`"✓"`), an
em dash (`"—"`) and the ⚠️ emoji. Every user-facing sentence, toast, dialog,
error message and label is now a resource.

### 6. String parity

| File | `<string>` entries |
|---|---|
| `res/values/strings.xml` (EN) | **626** |
| `res/values-ar/strings.xml` (AR) | **626** |

The key sets were diffed with `sort` + `diff` and are **byte-identical in name
and order-independent membership**. 22 new keys were added in this pass,
including `language_english`, `language_arabic`, `settings_language_applied`,
`log_language_changed`, `log_theme_changed`, `theme_dark`, `theme_light`,
`log_settings_reset`, `log_logs_cleared`, `main_tagline`, `main_chip_logcat`,
`protection_exit`, `log_file_selected`, `log_confirm_accepted`,
`log_telegram_failed`, `log_whatsapp_failed`, `log_logs_exported`,
`log_logs_copied`, `log_storage_denied`, `log_premium_tool_opened`,
`log_share`, `log_share_failed`.

### 7. Trial / Premium integrity (unchanged behaviour, re-verified)

* App still boots as **Trial** (`Prefs.licensePremium()` defaults to `false`).
* The 50 `JUZ-PREM-XXXX-YYYY` serials and the HMAC device binding are
  untouched.
* `LogManager.capacity()` and `trialCapped()` now resolve premium state through
  `LicenseManager.isPremium(appContext)` rather than the raw preference, so
  editing the pref file no longer unlocks the 4000-line buffer. Trial stays
  hard-capped at **100** lines.
* Badge strings are localized: `license_badge_trial` = `TRIAL` / `تجريبي`,
  `license_badge_premium` = `PREMIUM` / `بريميوم`. `SettingsActivity` calls
  `recreate()` after activation, so the badge flips language and state in the
  same frame.
* All **24** premium offline tools remain registered in
  `PremiumToolsActivity`; nothing in the engine package was modified in this
  pass.

## Build verification (this pass)

```
./gradlew assembleDebug assembleRelease
BUILD SUCCESSFUL in 10s
69 actionable tasks: 69 up-to-date
```

| Artifact | Size |
|---|---|
| `Juzoor-4.3.0-debug.apk` | 7.7 MB |
| `Juzoor-4.3.0-release.apk` (R8) | 3.4 MB |

`apksigner verify --print-certs` on the release APK:

```
Signer #1 certificate DN: CN=Rami El-Banna, OU=Juzoor, O=Juzoor, L=Cairo, C=EG
Signer #1 certificate SHA-256 digest: 0569bd7eae9996023b5b373e0a314b96ac1fb402eba64b3a03ca100d88e44c41
Signer #1 certificate SHA-1 digest:   cde655ab27b3560e3d05fac7565562336a5ebf42
```

Static checks on the compiled debug dex confirmed `AppCompatDelegate`
(90 references), `setApplicationLocales` and the `Localization` tag are all
present in the shipped binary.

---

# Phase 3 — Localization Persistence, Strict Trial Gating & 22 New Offline Engines

## 1. The localization bug and its root cause

Language changes made in **Settings → Languages** reverted as soon as the user
pressed Back into `MainActivity`. The cause was structural rather than cosmetic:
an Activity that is already alive in the back stack is never re-attached, so
`attachBaseContext()` is not invoked again and the Activity keeps the `Resources`
object it was created with. `BaseActivity.onResume()` compared only the font
scale against the last applied value — `appliedLang` was assigned but never
compared — so a language switch produced no rebuild at all.

`BaseActivity` now carries a single `ensureLocale()` routine that compares **both**
the saved language tag and the font scale with the values this instance was built
with, and calls `recreate()` when either differs:

```java
protected boolean ensureLocale() {
    String saved = Prefs.lang();
    boolean langChanged = !saved.equals(appliedLang);
    boolean fontChanged = Math.abs(Prefs.fontScale() - appliedFontScale) > 0.001f;
    if (!langChanged && !fontChanged) return false;
    appliedLang = saved;
    appliedFontScale = Prefs.fontScale();
    localeRecreating = true;
    Log.d(App.LOCALE_TAG, getClass().getSimpleName()
            + " rebuilding for locale: " + LocaleHelper.code());
    recreate();
    return true;
}
```

`MainActivity.onResume()` early-returns while `localeRecreating` is set, which
removes the single frame of stale text that a naive `recreate()` produces. Because
the fix lives in `BaseActivity`, every screen in the app — Main, Settings, License,
Premium Tools, Tool host, Live Canvas, Logcat, File Browser — inherits it.

## 2. Mandatory logcat contract

Every Activity now emits, on creation:

```
D/Localization: MainActivity loaded with locale: EN
D/Localization: MainActivity resumed with locale: EN
```

and on a language switch:

```
D/Localization: Language changed to: AR
D/Localization: SettingsActivity rebuilding for locale: AR
D/Localization: MainActivity loaded with locale: AR
```

The Trial/Premium badge and the `@juzooor` Telegram row are rebuilt inside
`build()`/`buildUi()`, so they re-render in the new language and the new tier on
the same `recreate()` pass.

## 3. Strict Trial enforcement

Trial is now limited to the basic unpacking path (APK, Smali, Resources). Locking
is enforced at three independent layers so that no single bypass unlocks the suite:

| Layer | Mechanism |
|---|---|
| UI | `🔒 LOCKED` chip on every premium row in `MainActivity` (11 screens) and `PremiumToolsActivity` (46 rows: 24 classic + 22 new) |
| Interaction | `LicenseGate.require()` shows the localized dialog and logs `W/License: Blocked access to <feature> in Trial mode` |
| Pipeline | `ConversionOptions.fromPrefs(Context)` resolves the tier through `LicenseManager.isPremium(context)` (device-bound HMAC) and forces nine premium stages off |

The nine stages disabled in Trial are `generateProject`, `javaTree`,
`sourceStubs`, `kotlinStubs`, `analyzeLibraries`, `decryptNative`,
`decryptStrings`, `securityScan`, `writeReport` and `projectTree`. Both call
sites (`ConversionService`, `BatchQueue`) now pass a `Context`, so a hand-edited
preference file cannot re-enable Jadx, Gradle project generation or Frida
injection.

Activation through one of the 50 hardcoded `JUZ-PREM-XXXX-YYYY` serials removes
every lock, persists the state and logs:

```
D/License: Activation Successful - Unlocked All Features
```

## 4. The 22 new offline engines

`engine/PremiumToolkit.java` (+ `engine/CryptoKit.java`) implements twenty-two
self-contained tools. Every one uses only `java.util.zip`, `java.security`,
`javax.crypto`, `android.util.Base64` and a hand-rolled DER encoder — no network
call, no new dependency, no native binary.

| # | Tool | Engine | Output |
|---|---|---|---|
| 1 | Offline Traffic Interceptor | `traffic()` | `proxy.conf`, host inventory |
| 2 | Signature Checker | `sigcheck()` | X.509 chain, debug/release verdict |
| 3 | Resource Obfuscator | `resObfuscate()` | `resource-mapping.csv` |
| 4 | App Cloner (Package Renamer) | `cloner()` | same-length UTF-16 package rewrite |
| 5 | Frida Gadget Injector | `frida()` | gadget config + smali loader |
| 6 | Anti-Debug & Root Bypass | `antiDebug()` | `antidebug-patch.txt` |
| 7 | Control Flow Graph Generator | `cfg()` | Graphviz DOT |
| 8 | Secrets & API Key Scanner | `secrets()` | 12 provider patterns |
| 9 | Dependency CVE Checker | `cve()` | 10-entry CVE table + version compare |
| 10 | ProGuard/R8 Deobfuscator | `deobfuscate()` | `mapping.txt` parse |
| 11 | Batch String Editor | `stringBatch()` | `strings.csv` |
| 12 | Auto-Decoder (Base64/XOR) | `decoder()` | Base64 + single-byte XOR brute force |
| 13 | Network Security Config Editor | `networkSecurity()` | generated XML |
| 14 | Smali Log Injector | `logInject()` | `trace-inject.smali` |
| 15 | Permission Remover | `permissionRemover()` | `permissions-remove.txt` |
| 16 | Zipalign & APK Optimizer | `zipalign()` | STORED 4-byte alignment |
| 17 | DEX to JAR Converter | `dexToJar()` | `classes*.dex` → JAR |
| 18 | Smali Try-Catch Injector | `tryCatch()` | template smali |
| 19 | Layout Element Remover | `layoutRemover()` | `layout-hide.txt` |
| 20 | Offline Translation Manager | `translationManager()` | `translations.csv` |
| 21 | Local Certificate Generator | `certgen()` → `CryptoKit` | RSA-2048 + X.509 v3 + PKCS#12 |
| 22 | 1-Click Bypass Suite | `bypassSuite()` | `bypass-suite.txt` |

`CryptoKit` builds a real RSA-2048 key pair, a self-signed X.509 v3 certificate
and a PKCS#12 container using hand-rolled DER (`tlv`, `seq`, `set`, `explicit`,
`integer`, `bitString`, `utc`, `oid`), writing `juzoor-local.crt`,
`juzoor-local.pem` and `juzoor-local.p12` (alias `juzoor`, password `juzoor2027`).

Each tool is hosted by `ToolActivity`, which shows the localized description, an
APK picker (reusing `FileBrowserActivity` in `pick` mode), a Run button and a
report card. The Run action re-enters `LicenseGate`, so even a direct intent
cannot execute an engine in Trial.

## 5. Feature matrix — Trial vs Premium

| # | Feature | Trial | Premium |
|---|---|---|---|
| 1 | Offline Traffic Interceptor | ❌ Locked | ✅ |
| 2 | Signature Checker | ❌ Locked | ✅ |
| 3 | Resource Obfuscator | ❌ Locked | ✅ |
| 4 | App Cloner (Package Renamer) | ❌ Locked | ✅ |
| 5 | Frida Gadget Injector | ❌ Locked | ✅ |
| 6 | Anti-Debug & Root Bypass | ❌ Locked | ✅ |
| 7 | Control Flow Graph Generator | ❌ Locked | ✅ |
| 8 | Secrets & API Key Scanner | ❌ Locked | ✅ |
| 9 | Dependency CVE Checker | ❌ Locked | ✅ |
| 10 | ProGuard/R8 Deobfuscator | ❌ Locked | ✅ |
| 11 | Batch String Editor | ❌ Locked | ✅ |
| 12 | Auto-Decoder (Base64/XOR) | ❌ Locked | ✅ |
| 13 | Network Security Config Editor | ❌ Locked | ✅ |
| 14 | Smali Log Injector | ❌ Locked | ✅ |
| 15 | Permission Remover | ❌ Locked | ✅ |
| 16 | Zipalign & APK Optimizer | ❌ Locked | ✅ |
| 17 | DEX to JAR Converter | ❌ Locked | ✅ |
| 18 | Smali Try-Catch Injector | ❌ Locked | ✅ |
| 19 | Layout Element Remover | ❌ Locked | ✅ |
| 20 | Offline Translation Manager | ❌ Locked | ✅ |
| 21 | Local Certificate Generator | ❌ Locked | ✅ |
| 22 | 1-Click Bypass Suite | ❌ Locked | ✅ |
| — | Basic unpack (APK / Smali / Resources) | ✅ | ✅ |
| — | Logcat ring buffer | 100 lines | 4000 lines |

## 6. Localization completeness

`res/values/strings.xml` and `res/values-ar/strings.xml` are at **679 keys each**
with zero missing keys in either direction. The 53 keys added in this phase cover
the new section header, the tool input/run/idle/running/done labels, the `OPEN`
badge, and the 22 titles plus 22 descriptions.

## 7. Build verification

```
./gradlew assembleDebug assembleRelease
BUILD SUCCESSFUL in 2m 1s
69 actionable tasks: 69 executed
```

| Artifact | Size |
|---|---|
| `Juzoor-4.3.0-debug.apk` | 8.1 MB |
| `Juzoor-4.3.0-release.apk` (R8, signed) | 3.5 MB |

Both builds completed on the first attempt with no compile errors.
