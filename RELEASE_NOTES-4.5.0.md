# Juzoor 4.5.0 — Universal Transpiler, Deep Reversing & Premium UI

**Version:** 4.5.0
**Version code:** 13
**Package:** `com.ramyelbanna.juzoor`
**Owner:** Rami El-Banna · © 2027
**Build:** `assembleDebug` + `assembleRelease` — both green, zero code warnings.

---

## 1. Core engine overhaul

### Unlimited string extraction
`engine/StringExtractor.java` removes **every minimum-length limit**. It scans DEX,
`.so`, and arbitrary binaries in overlapping 256 KB chunks and emits **all** strings:

- ASCII pass — printable `0x20–0x7E` plus tab, no floor.
- UTF-8 pass — validates continuation bytes, rejects surrogates and `cp > 0x10FFFF`.
- UTF-16LE / UTF-16BE passes — byte-sliding so odd-aligned runs are still caught.

The total count (ascii / utf8 / utf16le / utf16be / encoded / total) is logged
accurately through `LogManager`. `NativeStrings` was likewise changed from a 4-byte
minimum to `MIN = 0`.

### Universal Smali → Source transpiler (Premium)
`engine/SmaliTranspiler.java` is a fully offline Smali AST parser that reconstructs
high-level control flow — `if/else`, loops, `switch`, `try/catch` — and renders it to
**Java, Kotlin, C++, C#, and Python** through local template codegen. Every run logs
`Log.i("Transpiler", "Transpiled Smali to [Language]")`. The target language is a
persisted preference and selectable from the tool screen and Settings.

### Deep cross-platform reversing (Premium)
- `engine/NativeDisasm.java` — local PE / ELF / Mach-O parser with x86, x86-64, ARM
  and ARM64 decoders producing assembly **and** C/C++ pseudo-code.
- `engine/DotNetIL.java` — local .NET metadata + IL parser emitting C# pseudo-code.
- `engine/AssetExtractor.java` — Unity `.assets`, Unreal `.pak` and Godot `.pck`
  unpacking, fully offline.

All parsers degrade gracefully: a malformed container yields a comment / `error`
field instead of an exception (zero-warning policy).

---

## 2. New feature matrix

### Free (Trial) — `FreeToolsActivity`
1. Basic Hex Viewer (read-only, ≤ 1 MB)
2. Hash Calculator (MD5 / SHA-1 / SHA-256)
3. APK Info Viewer (package, version, permissions, icon)
4. Quick Log Search
5. Basic Image Viewer
6. Theme Switcher (Dark / Light Material 3)

### Premium — `ProToolkit`
1. Universal Smali Transpiler
2. Smali Pseudo-Debugger (breakpoints / step trace)
3. Asset Repacker
4. Advanced Obfuscator (rename to `a/b/c`)
5. Certificate Cloner
6. Script Decompiler (`.pyc` / `luac` / JSON)
7. Xposed / Native Hook Generator
8. Database Extractor (Realm / Room)
9. Deep Native Disassembler

---

## 3. Professional UI/UX & architecture

- **Material 3 / Material You** — `Theme.Material3.DayNight.NoActionBar`, dynamic
  colour from the wallpaper (API 27+, gold-envelope clamped), tonal surfaces,
  rounded corners (8/12/16/20/28 dp), and smooth enter/press/pop animations.
- **Bottom navigation** (Home · Tools · Logcat · Settings) via `ui/BottomNav.java`.
- **Gold emblem background** — vector gradient + hexagon + “J” mark on `MainActivity`
  and `PremiumToolsActivity`, togglable in Settings.
- **MVVM** — `engine/mvvm/TaskResult`, `TaskRepository` (daemon IO pool) and
  `TaskViewModel` (LiveData, main-thread marshalling, `onCleared()` shutdown) so all
  engine work runs off the UI thread with no leaks.

---

## 4. Advanced self-protection

`SecurityGuard` now detects Frida, Xposed/LSPosed, Magisk/KernelSU, dynamic
instrumentation, emulators, and verifies the APK’s own signing certificate against a
pinned SHA-256. On a threat it shows the localized black screen
(“Security Threat Detected”), writes an alert record, and logs
`Log.e("Security", "Tamper detected: [Reason]")`.

Pinned certificate SHA-256:
`0569bd7eae9996023b5b373e0a314b96ac1fb402eba64b3a03ca100d88e44c41`

---

## 5. Settings, localization & logging

New Settings sections — **Interface**, **Reversing**, **Strings** — cover: background
logo, dynamic colour, animations, deep disassembly, pseudo-debugger, and transpiler
language. Every toggle is persisted in `SharedPreferences`.

Every new string lives in `values/strings.xml` and `values-ar/strings.xml`
(**771 / 771 parity, zero missing keys**), and every action logs to both Android
Logcat and the in-app live canvas using localized resources.

---

## 6. Deliverables

| File | Description |
|------|-------------|
| `Juzoor-4.5.0-release.apk` | Signed release APK (v1+v2+v3) |
| `Juzoor-4.5.0-debug.apk` | Debug APK |
| `Juzoor-4.5.0-source.zip` | Updated full source tree |

100% offline. No telemetry. No network permissions required for any tool.
