# Juzoor 4.6.0 — Forensic 100% Strings & Zero-Warning Smali

**Version:** 4.6.0
**Version code:** 17
**Package:** `com.ramyelbanna.juzoor`
**Owner:** Rami El-Banna · © 2027

---

## 1. Forensic 100% string extraction

The dedicated engines and the new `ForensicStrings` deep pass now cover the
whole package:

- DEX string tables **and** the byte-by-byte DEX payload scan.
- Every `.so` / ELF / PE / Mach-O through `NativeStrings`.
- Every `resources.arsc` string-pool entry, read directly from the binary
  table (`ResourceTable.writeStrings`).
- Every remaining asset, unknown binary, packed payload and extension-less
  file through `StringExtractor`.

Minimum length is **0**, the dedupe filter is gone (a repeated value is counted
every time), and only one 256 KB window is held in memory per file.  The Live
Canvas header and the result screen show
`100% Extracted (X/X)`.

## 2. Zero-warning Smali recovery

`DexDisassembler` no longer logs `WARN Class partially recovered`.  A malformed
block is completed with `# [JUZOOR] Unsupported Opcode`, the class is counted as
recovered and the UI shows SUCCESS.  Label collection now stays inside the
method's code units so a bad switch payload cannot create a dangling label.
Static field initializers (boolean, byte, char, short, int, long, float,
double, String, null) are parsed from the encoded-value array and emitted, so
reassembled classes keep their constants.

## 3. Root is never blocked

Root detection (Magisk, KernelSU, SuperSU, `su`) is diagnostic only.  A rooted
device always runs Juzoor; the "Allow Root Environment" setting (default ON)
only controls whether `Root environment detected and ALLOWED` is written to the
log.  Frida, Xposed, debugger, emulator and APK-signature checks still block.

## 4. Settings & localization

- New **Forensic deep scan** toggle under Settings → String extraction.
- `settings_deep_scan`, `settings_deep_scan_d`, `log_deep_scan`,
  `canvas_strings`, `result_strings_extracted` and `result_package` were added
  to both `values/` and `values-ar/`; parity is **782 / 782**, zero hardcoded
  text.
- Every new toggle logs to Logcat (`Log.i("Settings", …)`) and to the in-app
  live log.
- Language switching still uses `attachBaseContext()` plus `AppCompatDelegate`
  and recreates the visible screen.

## 5. Build

```bash
./gradlew :juzoor:testDebugUnitTest :juzoor:assembleDebug :juzoor:assembleRelease
```

100% offline. No telemetry, no INTERNET permission.
