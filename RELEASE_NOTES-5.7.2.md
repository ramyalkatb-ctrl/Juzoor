# Juzoor 5.7.2 — security false positive fixed

**Version:** 5.7.2 (versionCode 32) · 100% offline · root optional

## Downloads

- `Juzoor-5.7.2-release.apk` — signed release build
- `Juzoor-5.7.2-debug.apk` — debug build, installs beside the release
- `Juzoor-5.7.2-source.zip` — complete Gradle project, no signing material
- `Juzoor-5.7.2-keystore.zip` — `juzoor-release.jks`, `release.properties`, `SIGNING.md`
- `Juzoor-5.7.2-project-and-keystore.zip` — project + the same signing bundle

## Highlights

- **No more false “Frida” security screen** — opening the modding suite could
  show the black warning and close the app when the phone had a Frida server
  or an Xposed manager installed, or even when an unrelated TCP connection had
  `69A2` somewhere in its hex address (for example 162.105.x.x). The guard now
  checks only `/proc/self/maps`, so it reacts to a Frida agent or Xposed bridge
  actually loaded into Juzoor. A tool installed elsewhere on a rooted phone is
  allowed, just like root itself.
- **Over-broad marker removed** — the generic `gum` match used to flag normal
  system libraries such as `libgumbo.so`; matching is now limited to real
  Frida/Xposed module names.
- **Everything from 5.7.1** — v2/v3 on-device signing with an automatic v1
  fallback, Logcat-only root diagnostics, My Device scanner, free modding
  suite, automatic backups, old/new Smali preview, DEX dry run, one-tap
  restore and `.jpatch` export/import.

## Verify

```bash
apksigner verify --print-certs Juzoor-5.7.2-release.apk
sha256sum -c dist/SHA256SUMS.txt
```
