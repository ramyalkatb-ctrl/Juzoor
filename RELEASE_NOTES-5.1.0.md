# Juzoor 5.1.0 (versionCode 22)

## Automatic delivery and signing

* `juzoor/auto-sign.sh` generates or reuses `release.jks` (alias `juzoor`,
  default password `juzoor2027`), writes `release.properties`, exports the
  certificate and compiles its SHA-256 into `BuildConfig.SIGNING_CERT_SHA256`.
* `SecurityGuard` accepts exactly the certificate that signed the build and
  still rejects any other signature, Frida/Xposed and a live debugger.
* Debug builds keep the `BuildConfig.DEBUG` bypass and its warning log.
* GitHub Actions now builds, signs and publishes **both** APKs on every push;
  no signing secret is required. `Juzoor-5.1.0-release.apk` and
  `Juzoor-5.1.0-debug.apk` are attached to the Release and copied to the
  repository root and `dist/`.

## Settings control center

* Editor: 10–24 sp font size, Monospace/Sans/Serif family, word wrap, line
  numbers, syntax highlighting and Dracula/Monokai/Solarized palettes.
* Engine: 1–8 Jadx threads, Low/Medium/High memory profile and automatic
  temporary-file cleanup.
* Interface: Off/Normal/Fast animation speed, Rounded/Square cards and a
  0–100% background logo opacity slider.
* Logcat: auto-scroll, 1,000/5,000/Unlimited buffer and TXT/CSV/JSON export.

## New tools

* Trial: DEX string searcher (string tables only, literal match) and a raw
  `assets/` extractor that preserves folders and bytes.
* Premium: dynamic manifest editor that toggles `debuggable`, `allowBackup`
  and `usesCleartextTraffic`, patches the binary AXML, rebuilds and re-signs.
* Premium: auto-string decryptor now detects Base64, Hex and single-byte XOR.

## UI/UX

* Shared-element transition from a project-tree row into the code editor.
* Material ripple on every button and card.
* Full English/Arabic resource parity for every new label and log message.
* Premium log ceiling raised to 10,000 lines; Trial remains capped at 100.

## Verification

* Unit tests: 81 passed.
* `assembleDebug` and `assembleRelease` succeeded.
* Release certificate SHA-256 matches `BuildConfig.SIGNING_CERT_SHA256`;
  v1/v2/v3 signature verification passes.
* Source ZIP rebuilt, extracted and rebuilt successfully.
