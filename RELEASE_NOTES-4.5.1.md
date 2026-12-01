# Juzoor 4.5.1 — Root Environment Allowed

**Version:** 4.5.1
**Version code:** 14
**Package:** `com.ramyelbanna.juzoor`
**Owner:** Rami El-Banna · © 2027

A focused security-policy release. Nothing else in the 4.5.0 feature set changed.

---

## 1. Root is no longer treated as tampering

Juzoor is a reverse-engineering suite, so it must run on rooted devices. The
previous guard closed the app whenever it saw Magisk, KernelSU, SuperSU, `su`
binaries or systemless-root paths. That is now gone:

- **Removed** the root/Magisk/KernelSU/`su` checks from the blocking path in
  `SecurityGuard.inspect()`. A rooted device never triggers the
  “Security Threat Detected” screen.
- **Added** `SecurityGuard.hasRootEnvironment(...)`, a non-blocking detector that
  inspects `/proc/self/maps` and the well-known systemless-root paths purely for
  reporting.
- On startup, when root is present, the app logs:
  `Log.i("Security", "Root environment detected and ALLOWED")`
  and mirrors it to the in-app live log.

## 2. Protections that remain

- Frida (`frida`, `gum`, `gadget`, `linjector`, default port `69A2`)
- Xposed / LSPosed / EdXposed / Substrate / Riru / Zygisk
- Live debugger / waiting-for-debugger
- Emulator fingerprints
- APK signature pinning against
  `0569bd7eae9996023b5b373e0a314b96ac1fb402eba64b3a03ca100d88e44c41`

Root is allowed; hooking and framework tampering are still blocked.

## 3. New setting — “Allow Root Environment”

- **EN:** Allow Root Environment — default **enabled**
- **AR:** السماح ببيئة الروت — الافتراضي **مفعل**

Located in **Settings → Security**, directly under the runtime-protection
description. Persisted in `SharedPreferences` as `allow_root`.

- Toggled **ON** (default): root detected, logged, app runs normally.
- Toggled **OFF**: strict 4.5.0 behaviour returns — root is blocked with the
  localized warning screen.

Each toggle writes `Log.i("Settings", "Allow Root environment: [true/false]")`
plus the localized `log_allow_root` entry in the in-app log.

## 4. Localization

Five new keys added to both `values/strings.xml` and `values-ar/strings.xml`:
`settings_allow_root`, `settings_allow_root_d`, `settings_allow_root_on`,
`settings_allow_root_off`, `log_allow_root`. Parity is **776 / 776**, zero
hardcoded text.

## 5. Deliverables

| File | Description |
|------|-------------|
| `Juzoor-4.5.1-release.apk` | Signed release APK (v1+v2+v3) |
| `Juzoor-4.5.1-debug.apk` | Debug APK |
| `Juzoor-4.5.1-source.zip` | Updated full source tree |

100% offline. No telemetry.
