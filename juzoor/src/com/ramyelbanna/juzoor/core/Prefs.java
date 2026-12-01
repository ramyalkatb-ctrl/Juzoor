package com.ramyelbanna.juzoor.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import java.io.File;

/** Typed access to every user preference. */
public final class Prefs {
    /** Product version shown by every screen and every generated report. */
    public static final String VERSION = "4.7.0";
    private static final String FILE = "juzoor";
    private static SharedPreferences sp;

    private Prefs() {
    }

    public static void init(Context context) {
        if (sp == null) sp = context.getApplicationContext().getSharedPreferences(FILE, 0);
    }

    private static boolean b(String key, boolean def) {
        return sp.getBoolean(key, def);
    }

    private static void set(String key, boolean v) {
        sp.edit().putBoolean(key, v).apply();
    }

    public static boolean dark() { return b("dark", true); }
    public static void setDark(boolean z) { set("dark", z); }

    public static String lang() { return sp.getString("lang", "ar"); }
    public static void setLang(String s) { sp.edit().putString("lang", s).apply(); }

    /** User selected font scale in the 1.00 – 1.50 range. */
    public static float fontScale() {
        float v = sp.getFloat("font_scale", 1.0f);
        if (v < 1.0f) return 1.0f;
        if (v > 1.5f) return 1.5f;
        return v;
    }

    public static void setFontScale(float v) {
        if (v < 1.0f) v = 1.0f;
        if (v > 1.5f) v = 1.5f;
        sp.edit().putFloat("font_scale", v).apply();
    }

    /** Restores every preference to its factory default. */
    public static void reset() {
        sp.edit().clear().apply();
    }

    public static String savePath() {
        return sp.getString("save_path",
                new File(Environment.getExternalStorageDirectory(), "Download").getAbsolutePath());
    }
    public static void setSavePath(String s) { sp.edit().putString("save_path", s).apply(); }

    /** SAF tree chosen for exports; empty means the legacy filesystem path. */
    public static String saveTreeUri() { return sp.getString("save_tree_uri", ""); }
    public static void setSaveTreeUri(String s) { sp.edit().putString("save_tree_uri", s == null ? "" : s).apply(); }

    public static boolean autoLog() { return b("auto_log", true); }
    public static void setAutoLog(boolean z) { set("auto_log", z); }

    public static boolean decodeResources() { return b("opt_res", true); }
    public static void setDecodeResources(boolean z) { set("opt_res", z); }

    public static boolean disassembleDex() { return b("opt_dex", true); }
    public static void setDisassembleDex(boolean z) { set("opt_dex", z); }

    public static boolean generateProject() { return b("opt_proj", true); }
    public static void setGenerateProject(boolean z) { set("opt_proj", z); }

    public static boolean copyAssets() { return b("opt_assets", true); }
    public static void setCopyAssets(boolean z) { set("opt_assets", z); }

    public static boolean notifications() { return b("notif", true); }
    public static void setNotifications(boolean z) { set("notif", z); }

    public static boolean keepWorkDir() { return b("keep_work", false); }
    public static void setKeepWorkDir(boolean z) { set("keep_work", z); }

    /* --- Juzoor 2.0 --- */
    public static boolean decryptNative() { return b("opt_native", true); }
    public static void setDecryptNative(boolean z) { set("opt_native", z); }

    public static boolean decryptStrings() { return b("opt_strings", true); }
    public static void setDecryptStrings(boolean z) { set("opt_strings", z); }

    public static boolean analyzeLibraries() { return b("opt_libs", true); }
    public static void setAnalyzeLibraries(boolean z) { set("opt_libs", z); }

    public static boolean writeReport() { return b("opt_report", true); }
    public static void setWriteReport(boolean z) { set("opt_report", z); }

    public static boolean javaTree() { return b("opt_java", true); }
    public static void setJavaTree(boolean z) { set("opt_java", z); }

    public static int logLevel() { return sp.getInt("log_level", 0); }
    public static void setLogLevel(int level) { sp.edit().putInt("log_level", level).apply(); }

    public static int conversions() { return sp.getInt("conversions", 0); }
    public static void bumpConversions() { sp.edit().putInt("conversions", conversions() + 1).apply(); }

    public static int errors() { return sp.getInt("errors", 0); }
    public static void bumpErrors() { sp.edit().putInt("errors", errors() + 1).apply(); }

    /* --- Juzoor 2.3+: security, source and signing --- */
    public static boolean securityScan() { return b("opt_security", true); }
    public static void setSecurityScan(boolean z) { set("opt_security", z); }

    public static boolean kotlinStubs() { return b("opt_kotlin", true); }
    public static void setKotlinStubs(boolean z) { set("opt_kotlin", z); }

    public static boolean signV1() { return b("sign_v1", true); }
    public static void setSignV1(boolean z) { set("sign_v1", z); }

    public static boolean signV2() { return b("sign_v2", true); }
    public static void setSignV2(boolean z) { set("sign_v2", z); }

    public static boolean signV3() { return b("sign_v3", true); }
    public static void setSignV3(boolean z) { set("sign_v3", z); }

    public static boolean defaultKey() { return b("sign_default_key", true); }
    public static void setDefaultKey(boolean z) { set("sign_default_key", z); }

    public static String keystorePath() { return sp.getString("keystore_path", ""); }
    public static void setKeystorePath(String s) { sp.edit().putString("keystore_path", s).apply(); }

    public static String keystoreAlias() { return sp.getString("keystore_alias", "juzoor"); }
    public static void setKeystoreAlias(String s) { sp.edit().putString("keystore_alias", s).apply(); }

    public static String keystorePass() { return sp.getString("keystore_pass", "juzoor"); }
    public static void setKeystorePass(String s) { sp.edit().putString("keystore_pass", s).apply(); }

    public static String lastSecurityReport() { return sp.getString("last_security", ""); }
    public static void setLastSecurityReport(String s) { sp.edit().putString("last_security", s).apply(); }

    public static int securityScans() { return sp.getInt("security_scans", 0); }
    public static void bumpSecurityScans() { sp.edit().putInt("security_scans", securityScans() + 1).apply(); }

    /* --- Juzoor 4.3.0: licensing (Trial is the factory default) --- */

    /** True only after a valid serial was activated on this device. */
    public static boolean licensePremium() { return b("lic_premium", false); }
    public static void setLicensePremium(boolean z) { set("lic_premium", z); }

    /** The serial that unlocked this installation (empty while on Trial). */
    public static String licenseSerial() { return sp.getString("lic_serial", ""); }
    public static void setLicenseSerial(String s) { sp.edit().putString("lic_serial", s == null ? "" : s).apply(); }

    /** HMAC(secret, deviceId|serial) captured at activation time. */
    public static String licenseToken() { return sp.getString("lic_token", ""); }
    public static void setLicenseToken(String s) { sp.edit().putString("lic_token", s == null ? "" : s).apply(); }

    /** Device fingerprint the license is bound to. */
    public static String licenseDevice() { return sp.getString("lic_device", ""); }
    public static void setLicenseDevice(String s) { sp.edit().putString("lic_device", s == null ? "" : s).apply(); }

    /** Epoch millis of the successful activation. */
    public static long licenseSince() { return sp.getLong("lic_since", 0L); }
    public static void setLicenseSince(long t) { sp.edit().putLong("lic_since", t).apply(); }

    /** Clears only the license block, leaving every other preference intact. */
    public static void clearLicense() {
        sp.edit().remove("lic_premium").remove("lic_serial").remove("lic_token")
                .remove("lic_device").remove("lic_since").apply();
    }

    /* --- Juzoor 4.3.0: first-run splash / terms --- */
    public static boolean termsAccepted() { return b("terms_accepted", false); }
    public static void setTermsAccepted(boolean z) { set("terms_accepted", z); }

    /** Live Logcat mirror toggle (independent of on-disk auto-save). */
    public static boolean liveLogging() { return b("live_logging", true); }
    public static void setLiveLogging(boolean z) { set("live_logging", z); }

    /* --- Juzoor 4.5.0: premium UI + deep reversing --- */

    /** Gold vector emblem painted behind the home and tools screens. */
    public static boolean bgLogo() { return b("ui_bg_logo", true); }
    public static void setBgLogo(boolean z) { set("ui_bg_logo", z); }

    /** Native disassembly stage (x86/ARM → assembly + C pseudo-code). */
    public static boolean deepDisasm() { return b("deep_disasm", true); }
    public static void setDeepDisasm(boolean z) { set("deep_disasm", z); }

    /** Smali pseudo-debugger (breakpoints + step trace). */
    public static boolean pseudoDebugger() { return b("pseudo_debug", true); }
    public static void setPseudoDebugger(boolean z) { set("pseudo_debug", z); }

    /**
     * 4.6.0 — forensic deep scan. When enabled, every file that the dedicated
     * DEX/ELF/ARSC engines did not already cover (assets, unknown binaries,
     * packed payloads) is streamed through {@link com.ramyelbanna.juzoor.engine.StringExtractor}.
     * Premium only; the pipeline forces it off for Trial.
     */
    public static boolean deepScan() { return b("deep_scan", true); }
    public static void setDeepScan(boolean z) { set("deep_scan", z); }

    /**
     * 4.6.0 — rooted devices are first-class citizens for a reversing suite.
     * A root environment is detected only for the diagnostics log; it is never
     * treated as a threat and never blocks the app. The setting exists so a
     * user can silence the root diagnostic line on a shared device.
     */
    public static boolean allowRoot() { return b("allow_root", true); }
    public static void setAllowRoot(boolean z) { set("allow_root", z); }

    /** Target language of the universal Smali transpiler. */
    public static String transpilerLang() { return sp.getString("transpiler_lang", "java"); }
    public static void setTranspilerLang(String s) {
        sp.edit().putString("transpiler_lang", s == null ? "java" : s).apply();
    }

    /** Material You dynamic accent sampled from the wallpaper (API 27+). */
    public static boolean dynamicColor() { return b("ui_dynamic_color", true); }
    public static void setDynamicColor(boolean z) { set("ui_dynamic_color", z); }

    /** Motion / transition animations. */
    public static boolean animations() { return b("ui_animations", true); }
    public static void setAnimations(boolean z) { set("ui_animations", z); }

    /** Count of strings recovered by the unrestricted extractor (last run). */
    public static int lastStringCount() { return sp.getInt("last_string_count", 0); }
    public static void setLastStringCount(int n) { sp.edit().putInt("last_string_count", n).apply(); }

    /** Last transpiler run summary, shown on the tools screen. */
    public static String lastTranspile() { return sp.getString("last_transpile", ""); }
    public static void setLastTranspile(String s) {
        sp.edit().putString("last_transpile", s == null ? "" : s).apply();
    }

    /* --- Juzoor 4.7.0: editor, cache and diagnostics --- */

    /** Code-viewer palette: dracula, monokai or solarized. */
    public static String codeTheme() {
        String v = sp.getString("code_theme", com.ramyelbanna.juzoor.engine.CodeTheme.DRACULA);
        return com.ramyelbanna.juzoor.engine.CodeTheme.id(v);
    }

    public static void setCodeTheme(String id) {
        sp.edit().putString("code_theme", com.ramyelbanna.juzoor.engine.CodeTheme.id(id)).apply();
    }

    /** Delete temporary unpacking files when the last screen is closed. */
    public static boolean autoClearCache() { return b("auto_clear_cache", false); }
    public static void setAutoClearCache(boolean z) { set("auto_clear_cache", z); }

    /** Java decompiler preference: jadx, cfr or procyon. */
    public static String defaultDecompiler() {
        // Engine unit tests run without an Application/SharedPreferences.
        if (sp == null) return "jadx";
        String v = sp.getString("decompiler", "jadx");
        if ("cfr".equals(v) || "procyon".equals(v)) return v;
        return "jadx";
    }

    public static void setDefaultDecompiler(String id) {
        if (id == null) id = "jadx";
        if (!"cfr".equals(id) && !"procyon".equals(id)) id = "jadx";
        sp.edit().putString("decompiler", id).apply();
    }

    /** Export format for the Logcat screen: txt, json or html. */
    public static String logExportFormat() {
        String v = sp.getString("log_export_format", "txt");
        if ("json".equals(v) || "html".equals(v)) return v;
        return "txt";
    }

    public static void setLogExportFormat(String id) {
        if (id == null) id = "txt";
        if (!"json".equals(id) && !"html".equals(id)) id = "txt";
        sp.edit().putString("log_export_format", id).apply();
    }

    /** Haptic feedback on every touch down. */
    public static boolean haptics() { return b("haptics", true); }
    public static void setHaptics(boolean z) { set("haptics", z); }

    /** Independent 100% - 200% zoom for the code editor. */
    public static float editorFontScale() {
        float v = sp.getFloat("editor_font_scale", 1.0f);
        if (v < 1.0f) return 1.0f;
        if (v > 2.0f) return 2.0f;
        return v;
    }

    public static void setEditorFontScale(float v) {
        if (v < 1.0f) v = 1.0f;
        if (v > 2.0f) v = 2.0f;
        sp.edit().putFloat("editor_font_scale", v).apply();
    }
}
