# Juzoor 5.9.0 — side-by-side install & cinematic hero

**Version:** 5.9.0 (versionCode 34) · 100% offline · root optional

## Downloads

- `Juzoor-5.9.0-release.apk` — signed release build
- `Juzoor-5.9.0-debug.apk` — debug build, installs beside the release
- `Juzoor-5.9.0-source.zip` — complete Gradle project, no signing material
- `Juzoor-5.9.0-keystore.zip` — `juzoor-release.jks`, `release.properties`, `SIGNING.md`

## What changed

A patched APK is signed with Juzoor's key, so Android cannot update the
original with it. 5.9.0 adds the missing installation layer:

1. **Analyze** — package, version, signature, SDK/ABI compatibility, split set,
   provider authorities, package references in manifest/DEX/resources/native
   assets, root state and exact install blockers.
2. **Clone** — a same-length package name is chosen, identity attributes are
   rewritten, DEX checksums are refreshed, every split is re-signed with one
   key, and the original package/class names stay valid.
3. **Install** — Android's `PackageInstaller` session (rootless, multi-APK) or
   root's silent `pm install`. The root-only **Replace & keep data** mode uses
   `pm uninstall -k`, installs the clone with the same package and restores the
   original APK automatically on failure.
4. **Merge** — resource-free ABI/density splits become one universal APK;
   resource-bearing splits are installed as one session.

The **My Device** tab exposes **Install alongside** for every app, and the
modding screen offers the same flow immediately after signing. The new
Cinematic Neon Matrix hero draws an original silhouette lifting the Android
robot, with digital rain, glow pulse and scanline; it is shown on the splash
and home screens and can be disabled in Settings.

All EN/AR strings are paired, every action is logged to Logcat and the Live
Canvas, and the 4.6–5.8 forensic extraction, zero-warning Smali recovery, free
modding suite, safety nets and automatic signing are retained.
