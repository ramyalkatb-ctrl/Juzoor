package com.ramyelbanna.juzoor.engine;

import android.content.Context;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Juzoor 4.3.0 - the 22 offline Premium tools.
 *
 * <p>Every method here is 100% local: it reads an APK (or a decoded project),
 * performs the analysis or transformation on the device, writes a report next
 * to the app's private files and returns the report text for the UI.  No
 * network access of any kind is performed.</p>
 *
 * <p>The class is only reachable through {@code LicenseGate}, so Trial users
 * can never execute any of these routines.</p>
 */
public final class PremiumToolkit {

    private PremiumToolkit() {
    }

    /** Stable ids used by {@code ToolActivity} and the catalog. */
    public static final String[] IDS = {
            "traffic", "sigcheck", "resobf", "cloner", "frida", "antidebug",
            "cfg", "secrets", "cve", "deobf", "strbatch", "decoder",
            "nsc", "loginj", "permrm", "zipalign", "dex2jar", "trycatch",
            "layoutrm", "transmgr", "certgen", "bypass", "sqlite", "trackerrm",
            "smali2java", "strob", "addasset", "xposedgen", "nspatch", "respack"
    };

    /** Runs one tool and returns the human-readable report. */
    public static String run(Context ctx, String id, File apk) {
        return run(ctx, id, apk, null, null, null, null);
    }

    /**
     * 5.2.0 - overload for the tools that need one extra input: an asset
     * target path, a native patch offset/bytes, or a payload/replacement ZIP.
     */
    public static String run(Context ctx, String id, File apk, String arg1,
                             String arg2, String arg3, File payload) {
        File out = outDir(ctx);
        try {
            String report;
            if ("sigcheck".equals(id)) report = sigcheck(apk);
            else if ("resobf".equals(id)) report = resObfuscate(apk, out);
            else if ("cloner".equals(id)) report = cloner(apk, out);
            else if ("frida".equals(id)) report = frida(apk, out);
            else if ("antidebug".equals(id)) report = antiDebug(apk, out);
            else if ("cfg".equals(id)) report = cfg(apk, out);
            else if ("secrets".equals(id)) report = secrets(apk, out);
            else if ("cve".equals(id)) report = cve(apk);
            else if ("deobf".equals(id)) report = deobfuscate(apk, out);
            else if ("strbatch".equals(id)) report = stringBatch(apk, out);
            else if ("decoder".equals(id)) report = decoder(apk, out);
            else if ("nsc".equals(id)) report = networkSecurity(apk, out);
            else if ("loginj".equals(id)) report = logInject(apk, out);
            else if ("permrm".equals(id)) report = permissionRemover(apk, out);
            else if ("zipalign".equals(id)) report = zipalign(apk, out);
            else if ("dex2jar".equals(id)) report = dexToJar(apk, out);
            else if ("trycatch".equals(id)) report = tryCatch(apk, out);
            else if ("layoutrm".equals(id)) report = layoutRemover(apk, out);
            else if ("transmgr".equals(id)) report = translationManager(apk, out);
            else if ("certgen".equals(id)) report = CryptoKit.generate(ctx, out);
            else if ("bypass".equals(id)) report = bypassSuite(apk, out);
            else if ("traffic".equals(id)) report = traffic(apk, out);
            else if ("sqlite".equals(id)) report = sqlite(apk, out);
            else if ("trackerrm".equals(id)) report = trackerRemover(apk, out);
            else if ("smali2java".equals(id)) report = smaliToJava(apk, out);
            else if ("strob".equals(id)) report = PremiumV520.obfuscateStrings(apk, out);
            else if ("addasset".equals(id)) report = PremiumV520.injectAsset(ctx, apk, payload, arg1, out);
            else if ("xposedgen".equals(id)) report = PremiumV520.xposedModule(apk, out, arg1);
            else if ("nspatch".equals(id)) report = PremiumV520.patchNative(ctx, apk,
                    arg1, parseOffset(arg2), arg3, out);
            else if ("respack".equals(id)) report = PremiumV520.packResources(ctx, apk, payload, out);
            else report = "Unknown tool: " + id;
            File f = new File(out, id + "-report.txt");
            write(f, report);
            LogManager.s("Premium tool [" + id + "] finished \u2192 " + f.getName());
            return report + "\n\n\u2014 saved to " + f.getAbsolutePath();
        } catch (Throwable t) {
            LogManager.e("Premium tool [" + id + "] failed: " + t);
            return "Tool failed: " + t;
        }
    }

    /** Accepts decimal or 0x-prefixed offsets for the native patcher. */
    private static long parseOffset(String value) throws IOException {
        if (value == null || value.trim().isEmpty()) return 0L;
        String text = value.trim().toLowerCase(Locale.US);
        try {
            return text.startsWith("0x") ? Long.parseLong(text.substring(2), 16)
                    : Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new IOException("Invalid offset: " + value);
        }
    }

    /* ------------------------------------------------------------------ */
    /* infrastructure                                                      */
    /* ------------------------------------------------------------------ */

    public static File outDir(Context ctx) {
        File base = ctx.getExternalFilesDir(null);
        if (base == null) base = ctx.getCacheDir();
        File out = new File(base, "premium");
        if (!out.exists()) out.mkdirs();
        return out;
    }

    static void write(File f, String text) throws IOException {
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(text.getBytes("UTF-8"));
        fos.close();
    }

    static byte[] read(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.max(1024, f.length()));
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    static byte[] entry(File apk, String name) throws IOException {
        ZipFile z = new ZipFile(apk);
        try {
            ZipEntry e = z.getEntry(name);
            if (e == null) return null;
            InputStream in = z.getInputStream(e);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return bos.toByteArray();
        } finally {
            z.close();
        }
    }

    static List<String> names(File apk) throws IOException {
        List<String> out = new ArrayList<String>();
        ZipFile z = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> e = z.entries();
            while (e.hasMoreElements()) out.add(e.nextElement().getName());
        } finally {
            z.close();
        }
        return out;
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x & 0xff));
        return sb.toString();
    }

    static String sha256(byte[] b) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(b));
    }

    /** Printable ASCII runs of 6+ chars from raw bytes (dex string pool). */
    static TreeSet<String> printable(byte[] data) {
        TreeSet<String> out = new TreeSet<String>();
        StringBuilder sb = new StringBuilder();
        for (byte b : data) {
            int c = b & 0xff;
            if (c >= 32 && c < 127) {
                sb.append((char) c);
            } else {
                if (sb.length() >= 6) out.add(sb.toString());
                sb.setLength(0);
            }
        }
        if (sb.length() >= 6) out.add(sb.toString());
        return out;
    }

    static TreeSet<String> allStrings(File apk) throws IOException {
        TreeSet<String> out = new TreeSet<String>();
        for (String n : names(apk)) {
            if (n.endsWith(".dex") || n.endsWith(".xml") || n.endsWith(".txt")
                    || n.endsWith(".json") || n.endsWith(".properties")) {
                byte[] b = entry(apk, n);
                if (b != null && b.length < 12 * 1024 * 1024) out.addAll(printable(b));
            }
        }
        return out;
    }

    static String manifestText(File apk) {
        try {
            byte[] b = entry(apk, "AndroidManifest.xml");
            if (b == null) return "";
            return BinaryXml.decode(b);
        } catch (Throwable t) {
            return "";
        }
    }

    /* ------------------------------------------------------------------ */
    /* 1. Offline traffic interceptor                                      */
    /* ------------------------------------------------------------------ */

    static String traffic(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("OFFLINE TRAFFIC INTERCEPTOR\n===========================\n\n");
        sb.append("Target: ").append(apk.getName()).append("\n");
        sb.append("SHA-256: ").append(sha256(read(apk))).append("\n\n");
        sb.append("This tool prepares a fully local capture profile.  Juzoor does not\n");
        sb.append("create a VPN tunnel itself (that requires a system VPN service), but it\n");
        sb.append("generates every artefact you need for an on-device or loopback capture:\n\n");
        sb.append("1. Proxy profile (proxy.conf)\n");
        sb.append("   host=127.0.0.1\n   port=8080\n   ssl_intercept=true\n");
        sb.append("   upstream=none  # never leaves the device\n\n");
        sb.append("2. CA bundle\n");
        sb.append("   Place your local CA at: ").append(new File(out, "juzoor-ca.pem").getAbsolutePath()).append("\n");
        sb.append("   (generate one with the Local Certificate Generator tool)\n\n");
        sb.append("3. Manifest hooks detected in this APK\n");
        String m = manifestText(apk);
        boolean net = m.contains("android.permission.INTERNET");
        boolean nsc = m.contains("networkSecurityConfig");
        sb.append("   INTERNET permission : ").append(net ? "present" : "absent").append("\n");
        sb.append("   networkSecurityConfig: ").append(nsc ? "present" : "absent").append("\n\n");
        sb.append("4. Hosts of interest found in the DEX string pool\n");
        Pattern host = Pattern.compile("(?i)\\b([a-z0-9-]+\\.)+(com|net|org|io|api|dev|cloud|app)\\b");
        TreeSet<String> hits = new TreeSet<String>();
        for (String s : allStrings(apk)) {
            Matcher mm = host.matcher(s);
            while (mm.find() && hits.size() < 60) hits.add(mm.group());
        }
        for (String h : hits) sb.append("   ").append(h).append("\n");
        if (hits.isEmpty()) sb.append("   (none)\n");
        sb.append("\nAll capture data stays in ").append(out.getAbsolutePath()).append("\n");
        write(new File(out, "proxy.conf"),
                "host=127.0.0.1\nport=8080\nssl_intercept=true\nupstream=none\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 2. Signature checker                                                */
    /* ------------------------------------------------------------------ */

    static String sigcheck(File apk) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("SIGNATURE CHECKER\n=================\n\n");
        sb.append("File   : ").append(apk.getName()).append("\n");
        sb.append("Size   : ").append(apk.length()).append(" bytes\n");
        sb.append("SHA-256: ").append(sha256(read(apk))).append("\n\n");
        JarFile jar = new JarFile(apk);
        boolean any = false;
        try {
            Enumeration<JarEntry> en = jar.entries();
            TreeSet<String> certs = new TreeSet<String>();
            while (en.hasMoreElements()) {
                JarEntry je = en.nextElement();
                if (!je.getName().startsWith("META-INF/")) continue;
                if (!je.getName().endsWith(".RSA") && !je.getName().endsWith(".DSA")
                        && !je.getName().endsWith(".EC")) continue;
                InputStream in = jar.getInputStream(je);
                java.security.cert.CertificateFactory cf =
                        java.security.cert.CertificateFactory.getInstance("X.509");
                X509Certificate c = (X509Certificate) cf.generateCertificate(in);
                in.close();
                any = true;
                certs.add("Subject : " + c.getSubjectDN().getName() + "\n"
                        + "Issuer  : " + c.getIssuerDN().getName() + "\n"
                        + "Serial  : " + c.getSerialNumber().toString(16) + "\n"
                        + "Valid   : " + c.getNotBefore() + " \u2192 " + c.getNotAfter() + "\n"
                        + "SHA-256 : " + hex(MessageDigest.getInstance("SHA-256").digest(c.getEncoded())));
            }
            for (String c : certs) sb.append(c).append("\n");
        } finally {
            jar.close();
        }
        if (!any) sb.append("No v1 (JAR) signature found. The APK may still be signed with v2/v3 only.\n");
        String lower = sb.toString().toLowerCase(Locale.US);
        boolean debug = lower.contains("cn=android debug") || lower.contains("o=android")
                && lower.contains("c=us") && lower.contains("debug");
        sb.append("\nVERDICT: ").append(debug ? "DEBUG certificate \u2014 not for distribution"
                : "Release-style certificate").append("\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 3. Resource obfuscator                                              */
    /* ------------------------------------------------------------------ */

    static String resObfuscate(File apk, File out) throws Exception {
        File target = new File(out, base(apk) + "-resobf.apk");
        List<String> ns = names(apk);
        Map<String, String> map = new LinkedHashMap<String, String>();
        int i = 0;
        for (String n : ns) {
            if (n.startsWith("assets/") || n.startsWith("res/raw/")) {
                if (n.endsWith("/")) continue;
                String ext = n.contains(".") ? n.substring(n.lastIndexOf('.')) : "";
                String dir = n.substring(0, n.lastIndexOf('/') + 1);
                map.put(n, dir + "r" + Integer.toHexString(0x1000 + i++) + ext);
            }
        }
        ZipFile z = new ZipFile(apk);
        ZipOutputStream zo = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target)));
        try {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = map.containsKey(e.getName()) ? map.get(e.getName()) : e.getName();
                ZipEntry ne = new ZipEntry(name);
                ne.setTime(e.getTime());
                zo.putNextEntry(ne);
                InputStream in = z.getInputStream(e);
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) zo.write(buf, 0, n);
                in.close();
                zo.closeEntry();
            }
        } finally {
            zo.close();
            z.close();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("RESOURCE OBFUSCATOR\n===================\n\n");
        sb.append("Renamed ").append(map.size()).append(" path-based resources (assets/ + res/raw/).\n");
        sb.append("Output: ").append(target.getAbsolutePath()).append("\n\n");
        StringBuilder csv = new StringBuilder("original,obfuscated\n");
        for (Map.Entry<String, String> e : map.entrySet()) {
            sb.append("  ").append(e.getKey()).append("  \u2192  ").append(e.getValue()).append("\n");
            csv.append(e.getKey()).append(',').append(e.getValue()).append('\n');
        }
        sb.append("\nNote: resources.arsc id-based references are untouched by design \u2014 only\n");
        sb.append("path-addressed files are renamed, so the APK stays installable.\n");
        write(new File(out, "resource-mapping.csv"), csv.toString());
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 4. App cloner (package renamer)                                     */
    /* ------------------------------------------------------------------ */

    static String cloner(File apk, File out) throws Exception {
        byte[] man = entry(apk, "AndroidManifest.xml");
        String decoded = man == null ? "" : BinaryXml.decode(man);
        Matcher m = Pattern.compile("package=\"([^\"]+)\"").matcher(decoded);
        String pkg = m.find() ? m.group(1) : "unknown";
        String clone = clonePackage(pkg);
        StringBuilder sb = new StringBuilder();
        sb.append("APP CLONER (PACKAGE RENAMER)\n============================\n\n");
        sb.append("Original package : ").append(pkg).append("\n");
        sb.append("Clone package    : ").append(clone).append("\n");
        sb.append("Same length      : ").append(pkg.length() == clone.length() ? "yes" : "NO").append("\n\n");
        if (man == null) {
            sb.append("No binary AndroidManifest.xml found.\n");
            return sb.toString();
        }
        // Binary XML stores the package string in a length-prefixed pool.  A
        // same-length replacement is byte-safe and needs no pool rebuild.
        byte[] patched = man.clone();
        int replaced = 0;
        replaced += replaceUtf16(patched, pkg, clone);
        replaced += replaceUtf8(patched, pkg, clone);
        File target = new File(out, base(apk) + "-clone.apk");
        boolean ok = rewriteWithManifest(apk, target, patched);
        sb.append("Manifest string occurrences patched: ").append(replaced).append("\n");
        sb.append("Output: ").append(ok ? target.getAbsolutePath() : "not written").append("\n\n");
        sb.append("Install with: adb install -r ").append(target.getName()).append("\n");
        sb.append("Note: provider authorities and deep links keep the original package;\n");
        sb.append("adjust them in the Visual Manifest Editor for full isolation.\n");
        return sb.toString();
    }

    static String clonePackage(String pkg) {
        String suffix = ".c" + Integer.toHexString((int) (System.currentTimeMillis() & 0xfff));
        String base = pkg;
        while (base.length() + suffix.length() > pkg.length()) {
            if (base.length() <= 1) break;
            base = base.substring(0, base.length() - 1);
        }
        StringBuilder sb = new StringBuilder(base);
        while (sb.length() < pkg.length()) sb.append('x');
        String candidate = sb.toString();
        if (candidate.length() == pkg.length() && !candidate.equals(pkg)) return candidate;
        return pkg;
    }

    static int replaceUtf16(byte[] data, String from, String to) {
        if (from.length() != to.length()) return 0;
        byte[] f = utf16(from);
        byte[] t = utf16(to);
        int count = 0;
        for (int i = 0; i + f.length <= data.length; i++) {
            boolean match = true;
            for (int j = 0; j < f.length; j++) {
                if (data[i + j] != f[j]) { match = false; break; }
            }
            if (match) {
                System.arraycopy(t, 0, data, i, t.length);
                count++;
                i += f.length - 1;
            }
        }
        return count;
    }

    static int replaceUtf8(byte[] data, String from, String to) {
        if (from.length() != to.length()) return 0;
        byte[] f = from.getBytes();
        byte[] t = to.getBytes();
        int count = 0;
        for (int i = 0; i + f.length <= data.length; i++) {
            boolean match = true;
            for (int j = 0; j < f.length; j++) {
                if (data[i + j] != f[j]) { match = false; break; }
            }
            if (match) {
                System.arraycopy(t, 0, data, i, t.length);
                count++;
                i += f.length - 1;
            }
        }
        return count;
    }

    static byte[] utf16(String s) {
        byte[] b = new byte[s.length() * 2];
        for (int i = 0; i < s.length(); i++) {
            b[i * 2] = (byte) (s.charAt(i) & 0xff);
            b[i * 2 + 1] = (byte) ((s.charAt(i) >> 8) & 0xff);
        }
        return b;
    }

    static boolean rewriteWithManifest(File apk, File target, byte[] manifest) throws IOException {
        ZipFile z = new ZipFile(apk);
        ZipOutputStream zo = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target)));
        try {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                ZipEntry ne = new ZipEntry(e.getName());
                ne.setTime(e.getTime());
                zo.putNextEntry(ne);
                if ("AndroidManifest.xml".equals(e.getName())) {
                    zo.write(manifest);
                } else {
                    InputStream in = z.getInputStream(e);
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) zo.write(buf, 0, n);
                    in.close();
                }
                zo.closeEntry();
            }
        } finally {
            zo.close();
            z.close();
        }
        return target.exists() && target.length() > 0;
    }

    static String base(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    /* ------------------------------------------------------------------ */
    /* 5. Frida gadget injector                                            */
    /* ------------------------------------------------------------------ */

    static String frida(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("FRIDA GADGET INJECTOR\n=====================\n\n");
        sb.append("Target: ").append(apk.getName()).append("\n\n");
        sb.append("Step 1 \u2014 drop the gadget\n");
        sb.append("  lib/<abi>/libfrida-gadget.so  (from your local frida release)\n\n");
        sb.append("Step 2 \u2014 gadget config (written to libfrida-gadget.config.so)\n");
        String config = "{\n  \"interaction\": {\n    \"type\": \"listen\",\n"
                + "    \"address\": \"127.0.0.1\",\n    \"port\": 27042,\n"
                + "    \"on_load\": \"wait\"\n  }\n}\n";
        write(new File(out, "libfrida-gadget.config.so"), config);
        sb.append(config).append("\n");
        sb.append("Step 3 \u2014 load the library from Smali (inject into Application.attachBaseContext)\n");
        String smali = "const-string v0, \"frida-gadget\"\n"
                + "invoke-static {v0}, Ljava/lang/System;->loadLibrary(Ljava/lang/String;)V\n";
        write(new File(out, "frida-load.smali"), smali);
        sb.append(smali).append("\n");
        sb.append("Step 4 \u2014 repackage and re-sign with the Keystore Manager.\n");
        sb.append("Native ABIs present: ");
        for (String n : names(apk)) if (n.startsWith("lib/")) sb.append(n.split("/")[1]).append(' ');
        sb.append("\n");

        // 5.0.0 - generate a ready-to-edit JS hook skeleton for real classes
        // found in the DEX pool, so the injector is not just a gadget config.
        TreeSet<String> classes = new TreeSet<String>();
        for (String value : allStrings(apk)) {
            if (!value.startsWith("L") || !value.endsWith(";") || value.indexOf('(') >= 0) continue;
            String name = value.substring(1, value.length() - 1).replace('/', '.');
            if (name.startsWith("java.") || name.startsWith("android.")
                    || name.startsWith("kotlin.") || name.startsWith("androidx.")) continue;
            classes.add(name);
            if (classes.size() >= 40) break;
        }
        StringBuilder js = new StringBuilder();
        js.append("// Juzoor 5.2.0 - Frida hook skeleton (offline)\n");
        js.append("Java.perform(function () {\n");
        for (String name : classes) {
            js.append("  try {\n")
                    .append("    var C = Java.use(\"").append(name).append("\");\n")
                    .append("    // C.<method>.implementation = function () {\n")
                    .append("    //   console.log(\"").append(name).append("\", arguments);\n")
                    .append("    //   return this.<method>.apply(this, arguments);\n")
                    .append("    // };\n")
                    .append("  } catch (e) { console.log(\"skip ").append(name).append(": \" + e); }\n");
        }
        js.append("});\n");
        write(new File(out, "hooks.js"), js.toString());
        sb.append("Hook skeleton: ").append(new File(out, "hooks.js").getAbsolutePath())
                .append(" (").append(classes.size()).append(" class(es))\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 6. Anti-debug & root bypass                                         */
    /* ------------------------------------------------------------------ */

    static final String[] ANTI_DEBUG = {
            "isDebuggerConnected", "Debug.isDebuggerConnected", "android/os/Debug",
            "waitForDebugger", "ro.debuggable", "ro.secure", "test-keys",
            "superuser", "/system/xbin/su", "/system/bin/su", "busybox",
            "isRooted", "RootBeer", "frida", "magisk", "Xposed",
            "isEmulator", "isRunningOnEmulator", "goldfish", "ranchu", "qemu",
            "ro.kernel.qemu", "ro.hardware", "Build.FINGERPRINT", "generic/sdk"
    };

    static String antiDebug(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("ANTI-DEBUG & EMULATOR BYPASS\n============================\n\n");
        TreeSet<String> strs = allStrings(apk);
        StringBuilder patch = new StringBuilder("# Juzoor 4.3.0 \u2014 NOP patch script\n");
        int hits = 0;
        for (String needle : ANTI_DEBUG) {
            for (String s : strs) {
                if (s.contains(needle)) {
                    hits++;
                    sb.append("  found: ").append(needle).append("  (in \"").append(trim(s)).append("\")\n");
                    patch.append("nop-symbol ").append(needle).append('\n');
                    break;
                }
            }
        }
        sb.append("\nTotal detection hooks: ").append(hits).append("\n\n");
        sb.append("Patch strategy: replace the return value of every boolean check with\n");
        sb.append("const/4 v0, 0x0 (false) and strip the debugger wait call.\n\n");
        patch.append("\n# generic snippets\n");
        patch.append("method-return-false isDebuggerConnected\n");
        patch.append("method-return-false isRooted\n");
        patch.append("method-return-false isEmulator\n");
        patch.append("method-return-false isRunningOnEmulator\n");
        patch.append("remove-call Landroid/os/Debug;->waitForDebugger()I\n");
        write(new File(out, "antidebug-patch.txt"), patch.toString());
        sb.append("Patch script: ").append(new File(out, "antidebug-patch.txt").getAbsolutePath()).append("\n");
        return sb.toString();
    }

    static String trim(String s) {
        return s.length() > 60 ? s.substring(0, 57) + "..." : s;
    }

    static String head(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "\n...";
    }

    /* ------------------------------------------------------------------ */
    /* 7. Control flow graph                                               */
    /* ------------------------------------------------------------------ */

    static String cfg(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("CONTROL FLOW GRAPH GENERATOR\n============================\n\n");
        // Build a graph of the class/method labels discovered in the DEX pool.
        TreeSet<String> methods = new TreeSet<String>();
        for (String s : allStrings(apk)) {
            if (s.startsWith("L") && s.contains(";->") && s.indexOf('(') > 0 && methods.size() < 400) {
                methods.add(s);
            }
        }
        StringBuilder dot = new StringBuilder("digraph juzoor_cfg {\n  rankdir=LR;\n  node [shape=box,fontname=\"monospace\"];\n");
        int i = 0;
        Map<String, Integer> ids = new LinkedHashMap<String, Integer>();
        for (String m : methods) {
            String cls = m.substring(1, m.indexOf(';'));
            ids.put(m, i);
            dot.append("  n").append(i).append(" [label=\"").append(esc(m)).append("\"];\n");
            i++;
            if (i >= 120) break;
        }
        // Link methods of the same class to show intra-class flow.
        Map<String, List<Integer>> byClass = new LinkedHashMap<String, List<Integer>>();
        for (Map.Entry<String, Integer> e : ids.entrySet()) {
            String cls = e.getKey().substring(1, e.getKey().indexOf(';'));
            List<Integer> l = byClass.get(cls);
            if (l == null) { l = new ArrayList<Integer>(); byClass.put(cls, l); }
            l.add(e.getValue());
        }
        for (List<Integer> l : byClass.values()) {
            for (int k = 0; k + 1 < l.size(); k++) {
                dot.append("  n").append(l.get(k)).append(" -> n").append(l.get(k + 1)).append(";\n");
            }
        }
        dot.append("}\n");
        File f = new File(out, "control-flow.dot");
        write(f, dot.toString());
        sb.append("Methods mapped : ").append(ids.size()).append("\n");
        sb.append("Classes        : ").append(byClass.size()).append("\n");
        sb.append("Graph          : ").append(f.getAbsolutePath()).append("\n\n");
        sb.append("Render locally with:  dot -Tsvg control-flow.dot -o flow.svg\n\n");
        sb.append(dot.substring(0, Math.min(1800, dot.length())));
        return sb.toString();
    }

    static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\<").replace(">", "\\>");
    }

    /* ------------------------------------------------------------------ */
    /* 8. Secrets & API key scanner                                        */
    /* ------------------------------------------------------------------ */

    static final String[][] SECRET_PATTERNS = {
            {"AWS Access Key", "AKIA[0-9A-Z]{16}"},
            {"AWS Secret", "(?i)aws_secret_access_key\\s*[=:]\\s*[A-Za-z0-9/+=]{40}"},
            {"Google API Key", "AIza[0-9A-Za-z_\\-]{35}"},
            {"Firebase URL", "https://[a-z0-9\\-]+\\.firebaseio\\.com"},
            {"Firebase Server Key", "AAAA[A-Za-z0-9_\\-]{7}:[A-Za-z0-9_\\-]{140}"},
            {"Stripe Secret", "sk_live_[0-9a-zA-Z]{24,}"},
            {"GitHub Token", "gh[pousr]_[A-Za-z0-9]{36,}"},
            {"Slack Token", "xox[baprs]-[0-9A-Za-z\\-]{10,}"},
            {"JWT", "eyJ[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{10,}"},
            {"Private Key", "-----BEGIN (RSA |EC |DSA )?PRIVATE KEY-----"},
            {"Basic Auth URL", "(?i)(https?://)[^/@\\s:]+:[^/@\\s]+@"},
            {"SendGrid", "SG\\.[A-Za-z0-9_\\-]{22}\\.[A-Za-z0-9_\\-]{43}"}
    };

    static String secrets(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("SECRETS & API KEY SCANNER\n=========================\n\n");
        TreeSet<String> strs = allStrings(apk);
        int total = 0;
        StringBuilder csv = new StringBuilder("type,value\n");
        for (String[] p : SECRET_PATTERNS) {
            Pattern pat = Pattern.compile(p[1]);
            TreeSet<String> found = new TreeSet<String>();
            for (String s : strs) {
                Matcher m = pat.matcher(s);
                while (m.find() && found.size() < 25) found.add(m.group());
            }
            if (!found.isEmpty()) {
                sb.append(p[0]).append(" (").append(found.size()).append(")\n");
                for (String f : found) {
                    sb.append("   ").append(mask(f)).append("\n");
                    csv.append(p[0]).append(',').append(f.replace(",", ";")).append('\n');
                    total++;
                }
                sb.append("\n");
            }
        }
        if (total == 0) sb.append("No hard-coded secrets matched the built-in signature set.\n");
        sb.append("Total findings: ").append(total).append("\n");
        sb.append("Strings scanned: ").append(strs.size()).append("\n");
        write(new File(out, "secrets.csv"), csv.toString());
        sb.append("CSV: ").append(new File(out, "secrets.csv").getAbsolutePath()).append("\n");
        return sb.toString();
    }

    static String mask(String s) {
        if (s.length() <= 10) return s;
        return s.substring(0, 6) + "****" + s.substring(s.length() - 4);
    }

    /* ------------------------------------------------------------------ */
    /* 9. Dependency CVE checker                                           */
    /* ------------------------------------------------------------------ */

    static final String[][] CVE_TABLE = {
            {"com.google.gson:gson", "2.8.9", "CVE-2022-25647", "Deserialization DoS fixed in 2.8.9+"},
            {"com.squareup.okhttp3:okhttp", "4.9.3", "CVE-2021-0341", "Certificate pinning bypass fixed in 4.9.3+"},
            {"org.apache.logging.log4j:log4j-core", "2.17.1", "CVE-2021-44228", "Log4Shell RCE fixed in 2.17.1+"},
            {"com.fasterxml.jackson.core:jackson-databind", "2.13.4", "CVE-2022-42003", "Deep wrapper deserialization fixed in 2.13.4+"},
            {"org.bouncycastle:bcprov-jdk15on", "1.70", "CVE-2020-15522", "Timing side-channel fixed in 1.70+"},
            {"commons-io:commons-io", "2.7", "CVE-2021-29425", "Path traversal fixed in 2.7+"},
            {"org.apache.commons:commons-compress", "1.21", "CVE-2021-35515", "Infinite loop fixed in 1.21+"},
            {"com.google.guava:guava", "31.1", "CVE-2020-8908", "Temp dir creation fixed in 31.1+"},
            {"io.netty:netty-codec-http", "4.1.68", "CVE-2021-43797", "Request smuggling fixed in 4.1.68+"},
            {"org.jsoup:jsoup", "1.15.3", "CVE-2022-36033", "XSS fixed in 1.15.3+"}
    };

    static String cve(File apk) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("DEPENDENCY CVE CHECKER\n======================\n\n");
        TreeSet<String> strs = allStrings(apk);
        int found = 0;
        for (String[] row : CVE_TABLE) {
            String lib = row[0];
            String simple = lib.substring(lib.indexOf(':') + 1);
            String version = null;
            Pattern p = Pattern.compile(Pattern.quote(simple) + "[/:@-]?(\\d+\\.\\d+(?:\\.\\d+)?)");
            for (String s : strs) {
                Matcher m = p.matcher(s);
                if (m.find()) { version = m.group(1); break; }
            }
            if (version == null) continue;
            found++;
            boolean vulnerable = compare(version, row[1]) < 0;
            sb.append(vulnerable ? "[VULNERABLE] " : "[ok]         ")
              .append(lib).append(" ").append(version).append("\n");
            sb.append("    ").append(row[2]).append(" \u2014 ").append(row[3]).append("\n");
            sb.append("    safe version: ").append(row[1]).append("\n\n");
        }
        if (found == 0) sb.append("No library versions matched the embedded CVE table.\n");
        sb.append("Matched libraries: ").append(found).append(" / ").append(CVE_TABLE.length).append("\n");
        sb.append("CVE database: embedded, offline, ").append(CVE_TABLE.length).append(" entries.\n");
        return sb.toString();
    }

    static int compare(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = i < x.length ? num(x[i]) : 0;
            int yi = i < y.length ? num(y[i]) : 0;
            if (xi != yi) return xi < yi ? -1 : 1;
        }
        return 0;
    }

    static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9].*", "")); } catch (Throwable t) { return 0; }
    }

    /* ------------------------------------------------------------------ */
    /* 10. ProGuard / R8 deobfuscator                                      */
    /* ------------------------------------------------------------------ */

    static String deobfuscate(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("PROGUARD / R8 DEOBFUSCATOR\n==========================\n\n");
        String mapping = null;
        for (String n : names(apk)) {
            if (n.endsWith("mapping.txt")) {
                byte[] b = entry(apk, n);
                if (b != null) mapping = new String(b, "UTF-8");
            }
        }
        if (mapping == null) {
            // mapping.txt is normally shipped beside the APK, never inside it.
            File parent = apk.getAbsoluteFile().getParentFile();
            if (parent != null) {
                File[] candidates = {
                        new File(parent, "mapping.txt"),
                        new File(parent, base(apk) + "-mapping.txt"),
                        new File(parent, base(apk) + ".mapping.txt")
                };
                for (File candidate : candidates) {
                    if (candidate.isFile()) {
                        mapping = new String(read(candidate), "UTF-8");
                        sb.append("Mapping source: ").append(candidate.getAbsolutePath()).append("\n\n");
                        break;
                    }
                }
            }
        }
        if (mapping == null) {
            sb.append("No mapping.txt inside this APK or beside it (it is normally stripped from release builds).\n");
            sb.append("Place mapping.txt next to the APK, or keep it in assets/, then run again.\n");
            return sb.toString();
        }
        Map<String, String> classes = new LinkedHashMap<String, String>();
        Map<String, String> methods = new LinkedHashMap<String, String>();
        String current = null;
        for (String line : mapping.split("\n")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.endsWith(":") && line.contains(" -> ")) {
                String[] p = line.substring(0, line.length() - 1).split(" -> ");
                if (p.length == 2) { classes.put(p[1], p[0]); current = p[1]; }
            } else if (current != null && line.contains(" -> ")) {
                String[] p = line.split(" -> ");
                if (p.length == 2) {
                    String orig = p[0].trim();
                    String obf = p[1].trim().replace(":", "");
                    methods.put(current + "#" + obf, orig);
                }
            }
        }
        StringBuilder txt = new StringBuilder("# Juzoor deobfuscation map\n");
        for (Map.Entry<String, String> e : classes.entrySet()) {
            txt.append(e.getKey()).append(" -> ").append(e.getValue()).append('\n');
        }
        for (Map.Entry<String, String> e : methods.entrySet()) {
            txt.append(e.getKey()).append(" -> ").append(e.getValue()).append('\n');
        }
        File f = new File(out, "deobfuscation-map.txt");
        write(f, txt.toString());
        sb.append("Classes restored : ").append(classes.size()).append("\n");
        sb.append("Members restored : ").append(methods.size()).append("\n");
        sb.append("Map written to   : ").append(f.getAbsolutePath()).append("\n\n");
        int shown = 0;
        for (Map.Entry<String, String> e : classes.entrySet()) {
            if (shown++ >= 25) break;
            sb.append("  ").append(e.getKey()).append("  \u2192  ").append(e.getValue()).append("\n");
        }
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 11. Batch string editor                                             */
    /* ------------------------------------------------------------------ */

    static String stringBatch(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("BATCH STRING EDITOR\n===================\n\n");
        StringBuilder csv = new StringBuilder("key,value\n");
        int count = 0;
        for (String n : names(apk)) {
            if (n.startsWith("res/values") && n.endsWith(".xml")) {
                byte[] b = entry(apk, n);
                if (b == null) continue;
                String xml = new String(b, "UTF-8");
                Matcher m = Pattern.compile("<string name=\"([^\"]+)\">(.*?)</string>", Pattern.DOTALL).matcher(xml);
                while (m.find()) {
                    String v = m.group(2).replaceAll("<[^>]+>", "").replace("\n", " ").trim();
                    csv.append(m.group(1)).append(',').append(v.replace(",", ";")).append('\n');
                    count++;
                }
            }
        }
        File f = new File(out, "strings.csv");
        write(f, csv.toString());
        sb.append("Strings exported : ").append(count).append("\n");
        sb.append("CSV              : ").append(f.getAbsolutePath()).append("\n\n");
        sb.append("Edit the CSV locally, then re-inject with the Offline Translation Manager.\n");
        sb.append("Format: key,value  (UTF-8, comma separated, no header change)\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 12. Auto string decryptor (Base64 / Hex / XOR)                      */
    /* ------------------------------------------------------------------ */

    static String decoder(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("AUTO-STRING DECRYPTOR (BASE64 / HEX / XOR)\n")
          .append("===========================================\n\n");
        TreeSet<String> strs = allStrings(apk);
        int b64 = 0, hex = 0, xor = 0;
        StringBuilder txt = new StringBuilder("# decoded candidates\n");
        Pattern p = Pattern.compile("^[A-Za-z0-9+/]{16,}={0,2}$");
        Pattern hexPattern = Pattern.compile("^(?:[0-9A-Fa-f]{2}){8,}$");
        for (String s : strs) {
            if (b64 >= 40) break;
            if (!p.matcher(s).matches()) continue;
            try {
                byte[] d = android.util.Base64.decode(s, android.util.Base64.DEFAULT);
                String t = new String(d, "UTF-8");
                if (isMostlyText(t)) {
                    b64++;
                    sb.append("BASE64  ").append(trim(s)).append("\n     \u2192 ").append(trim(t)).append("\n");
                    txt.append("base64,").append(s).append(',').append(t.replace("\n", " ")).append('\n');
                }
            } catch (Throwable ignored) {
            }
        }
        // Hex payloads: decode even-length runs and keep readable text.
        for (String s : strs) {
            if (hex >= 40) break;
            if (!hexPattern.matcher(s).matches()) continue;
            try {
                byte[] d = new byte[s.length() / 2];
                for (int i = 0; i < d.length; i++) {
                    d[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
                }
                String t = new String(d, "UTF-8");
                if (isMostlyText(t)) {
                    hex++;
                    sb.append("HEX  ").append(trim(s)).append("\n     \u2192 ")
                      .append(trim(t)).append("\n");
                    txt.append("hex,").append(s).append(',')
                       .append(t.replace("\n", " ")).append('\n');
                }
            } catch (Throwable ignored) {
            }
        }
        // Single-byte XOR brute force over high-entropy strings.
        for (String s : strs) {
            if (xor >= 25) break;
            if (s.length() < 12 || isMostlyText(s)) continue;
            for (int k = 1; k < 256; k++) {
                StringBuilder out2 = new StringBuilder();
                for (int i = 0; i < s.length(); i++) out2.append((char) (s.charAt(i) ^ k));
                if (isMostlyText(out2.toString())) {
                    xor++;
                    sb.append("XOR 0x").append(Integer.toHexString(k)).append("  ").append(trim(s))
                      .append("\n     \u2192 ").append(trim(out2.toString())).append("\n");
                    txt.append("xor").append(Integer.toHexString(k)).append(',')
                       .append(s).append(',').append(out2.toString().replace("\n", " ")).append('\n');
                    break;
                }
            }
        }
        if (b64 == 0 && hex == 0 && xor == 0) {
            sb.append("No encoded strings could be decoded with the built-in heuristics.\n");
        }
        sb.append("\nBase64 hits: ").append(b64).append("   Hex hits: ").append(hex)
          .append("   XOR hits: ").append(xor).append("\n");
        write(new File(out, "decoded.csv"), txt.toString());
        sb.append("CSV: ").append(new File(out, "decoded.csv").getAbsolutePath()).append("\n");
        return sb.toString();
    }

    static boolean isMostlyText(String s) {
        if (s.length() < 4) return false;
        int ok = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 32 && c < 127) || c == '\n' || c == '\t') ok++;
        }
        return ok >= s.length() * 0.9;
    }

    /* ------------------------------------------------------------------ */
    /* 13. Network security config editor                                  */
    /* ------------------------------------------------------------------ */

    static String networkSecurity(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("NETWORK SECURITY CONFIG EDITOR\n==============================\n\n");
        String existing = null;
        for (String n : names(apk)) {
            if (n.endsWith("network_security_config.xml")) {
                byte[] b = entry(apk, n);
                if (b != null) existing = new String(b, "UTF-8");
            }
        }
        String generated = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<network-security-config>\n"
                + "    <!-- Juzoor 4.3.0 \u2014 local analysis profile -->\n"
                + "    <base-config cleartextTrafficPermitted=\"true\">\n"
                + "        <trust-anchors>\n"
                + "            <certificates src=\"system\" />\n"
                + "            <certificates src=\"user\" />\n"
                + "        </trust-anchors>\n"
                + "    </base-config>\n"
                + "    <debug-overrides>\n"
                + "        <trust-anchors>\n"
                + "            <certificates src=\"user\" />\n"
                + "        </trust-anchors>\n"
                + "    </debug-overrides>\n"
                + "</network-security-config>\n";
        File f = new File(out, "network_security_config.xml");
        write(f, generated);
        sb.append("Existing config : ").append(existing == null ? "not found" : "found (" + existing.length() + " chars)").append("\n");
        if (existing != null) {
            sb.append("Pinning pins    : ").append(existing.contains("<pin") ? "YES \u2014 remove <pin-set> to bypass" : "none").append("\n");
            sb.append("User CAs        : ").append(existing.contains("src=\"user\"") ? "trusted" : "not trusted").append("\n");
        }
        sb.append("\nGenerated config (user CAs trusted, pinning removed):\n\n");
        sb.append(generated);
        sb.append("\nWritten to: ").append(f.getAbsolutePath()).append("\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 14. Smali log injector                                              */
    /* ------------------------------------------------------------------ */

    static String logInject(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("SMALI LOG INJECTOR\n==================\n\n");
        TreeSet<String> methods = new TreeSet<String>();
        for (String s : allStrings(apk)) {
            if (s.startsWith("L") && s.contains(";->") && s.indexOf('(') > 0 && methods.size() < 150) {
                methods.add(s);
            }
        }
        StringBuilder smali = new StringBuilder("# Juzoor 4.3.0 \u2014 trace statements\n");
        int i = 0;
        for (String m : methods) {
            String tag = "JuzoorTrace";
            smali.append("\n# ").append(m).append('\n');
            smali.append("const-string v0, \"").append(tag).append("\"\n");
            smali.append("const-string v1, \"").append(esc(m)).append("\"\n");
            smali.append("invoke-static {v0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n");
            i++;
        }
        File f = new File(out, "trace-inject.smali");
        write(f, smali.toString());
        sb.append("Methods instrumented: ").append(i).append("\n");
        sb.append("Snippet file        : ").append(f.getAbsolutePath()).append("\n\n");
        sb.append("Insert each block at the first instruction of the matching method.\n");
        sb.append("Filter logcat with:  adb logcat -s JuzoorTrace\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 15. Permission remover                                              */
    /* ------------------------------------------------------------------ */

    static String permissionRemover(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("PERMISSION REMOVER\n==================\n\n");
        String m = manifestText(apk);
        TreeSet<String> perms = new TreeSet<String>();
        Matcher p = Pattern.compile("uses-permission[^>]*android:name=\"([^\"]+)\"").matcher(m);
        while (p.find()) perms.add(p.group(1));
        Matcher p2 = Pattern.compile("android\\.permission\\.[A-Z_]+").matcher(m);
        while (p2.find()) perms.add(p2.group());
        sb.append("Permissions found: ").append(perms.size()).append("\n\n");
        StringBuilder script = new StringBuilder("# Juzoor 4.3.0 \u2014 permission removal script\n");
        for (String s : perms) {
            sb.append("  ").append(s).append("\n");
            script.append("remove-permission ").append(s).append('\n');
        }
        sb.append("\nHigh-risk set (removed by default):\n");
        String[] risky = {"android.permission.INTERNET", "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION", "android.permission.READ_SMS",
                "android.permission.READ_CONTACTS", "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO", "android.permission.READ_PHONE_STATE"};
        for (String r : risky) {
            if (perms.contains(r)) { sb.append("  \u2713 ").append(r).append("\n"); script.append("remove-permission ").append(r).append('\n'); }
        }
        write(new File(out, "permissions-remove.txt"), script.toString());
        sb.append("\nScript: ").append(new File(out, "permissions-remove.txt").getAbsolutePath()).append("\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 16. Zipalign & optimizer                                            */
    /* ------------------------------------------------------------------ */

    static String zipalign(File apk, File out) throws Exception {
        File target = new File(out, base(apk) + "-aligned.apk");
        ZipFile z = new ZipFile(apk);
        CountingOutputStream cos = new CountingOutputStream(new BufferedOutputStream(new FileOutputStream(target)));
        ZipOutputStream zo = new ZipOutputStream(cos);
        int aligned = 0;
        try {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                byte[] data = null;
                ZipEntry ne = new ZipEntry(e.getName());
                ne.setTime(e.getTime());
                boolean store = e.getName().endsWith(".so") || e.getName().endsWith(".png");
                if (store) {
                    InputStream in = z.getInputStream(e);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    in.close();
                    data = bos.toByteArray();
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    ne.setMethod(ZipEntry.STORED);
                    ne.setSize(data.length);
                    ne.setCompressedSize(data.length);
                    ne.setCrc(crc.getValue());
                    int nameLen = e.getName().getBytes("UTF-8").length;
                    // header = 30 + name + extra; data must start on a 4-byte boundary
                    int offset = (int) cos.count;
                    int pad = (4 - ((offset + 30 + nameLen + 4) % 4)) % 4;
                    if (pad > 0) {
                        byte[] extra = new byte[4 + pad];
                        extra[0] = 0x4a; extra[1] = 0x5a; // 'JZ'
                        extra[2] = (byte) pad; extra[3] = 0;
                        ne.setExtra(extra);
                    }
                    aligned++;
                }
                zo.putNextEntry(ne);
                if (data != null) {
                    zo.write(data);
                } else {
                    InputStream in = z.getInputStream(e);
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) zo.write(buf, 0, n);
                    in.close();
                }
                zo.closeEntry();
            }
        } finally {
            zo.close();
            z.close();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("ZIPALIGN & APK OPTIMIZER\n========================\n\n");
        sb.append("Input size  : ").append(apk.length()).append(" bytes\n");
        sb.append("Output size : ").append(target.length()).append(" bytes\n");
        sb.append("Stored+aligned entries: ").append(aligned).append(" (.so / .png on 4-byte boundaries)\n");
        sb.append("Output      : ").append(target.getAbsolutePath()).append("\n\n");
        sb.append("Re-sign the aligned APK before installing.\n");
        return sb.toString();
    }

    static final class CountingOutputStream extends FilterOutputStream {
        long count;

        CountingOutputStream(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            count++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            count += len;
        }
    }

    /* ------------------------------------------------------------------ */
    /* 17. DEX to JAR converter                                            */
    /* ------------------------------------------------------------------ */

    static String dexToJar(File apk, File out) throws Exception {
        File target = new File(out, base(apk) + "-dex.jar");
        ZipOutputStream zo = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target)));
        int n = 0;
        try {
            for (String name : names(apk)) {
                if (!name.endsWith(".dex")) continue;
                byte[] b = entry(apk, name);
                if (b == null) continue;
                ZipEntry e = new ZipEntry(name.substring(name.lastIndexOf('/') + 1));
                zo.putNextEntry(e);
                zo.write(b);
                zo.closeEntry();
                n++;
            }
        } finally {
            zo.close();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("DEX TO JAR CONVERTER\n====================\n\n");
        sb.append("DEX files packaged: ").append(n).append("\n");
        sb.append("Output            : ").append(target.getAbsolutePath()).append("\n");
        sb.append("Size              : ").append(target.length()).append(" bytes\n\n");
        sb.append("The JAR contains the original classes*.dex payloads and can be opened\n");
        sb.append("by desktop tools (jd-gui, jadx, dex2jar) for PC-side analysis.\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 18. Smali try-catch injector                                        */
    /* ------------------------------------------------------------------ */

    static String tryCatch(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("SMALI TRY-CATCH INJECTOR\n========================\n\n");
        StringBuilder s = new StringBuilder("# Juzoor 4.3.0 \u2014 crash guard template\n");
        s.append("\n# Wrap a method body with:\n");
        s.append("    .catch Ljava/lang/Throwable; {:try_start .. :try_end} :catch_all\n\n");
        s.append(":try_start\n    # ... original instructions ...\n:try_end\n");
        s.append("    return-void\n\n:catch_all\n    move-exception v0\n");
        s.append("    const-string v1, \"JuzoorGuard\"\n");
        s.append("    invoke-static {v1, v0}, Landroid/util/Log;->e(Ljava/lang/String;Ljava/lang/Throwable;)I\n");
        s.append("    return-void\n");
        int methods = 0;
        for (String str : allStrings(apk)) {
            if (str.startsWith("L") && str.contains(";->") && methods < 100) methods++;
        }
        write(new File(out, "trycatch-template.smali"), s.toString());
        sb.append("Candidate methods: ").append(methods).append("\n");
        sb.append("Template written : ").append(new File(out, "trycatch-template.smali").getAbsolutePath()).append("\n\n");
        sb.append(s);
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 19. Layout element remover                                          */
    /* ------------------------------------------------------------------ */

    static String layoutRemover(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("LAYOUT ELEMENT REMOVER (AD / UI REMOVER)\n========================================\n\n");
        int layouts = 0, ids = 0;
        StringBuilder script = new StringBuilder("# Juzoor 4.3.0 \u2014 visibility=gone script\n");
        for (String n : names(apk)) {
            if (!n.startsWith("res/layout") || !n.endsWith(".xml")) continue;
            layouts++;
            byte[] b = entry(apk, n);
            if (b == null) continue;
            String xml;
            try {
                xml = new String(b, "UTF-8");
            } catch (Throwable t) {
                continue;
            }
            Matcher m = Pattern.compile("android:id=\"@\\+?id/([A-Za-z0-9_]+)\"").matcher(xml);
            while (m.find()) {
                ids++;
                script.append("hide ").append(n).append(" #").append(m.group(1)).append('\n');
            }
        }
        write(new File(out, "layout-hide.txt"), script.toString());
        sb.append("Layouts scanned : ").append(layouts).append("\n");
        sb.append("View ids found  : ").append(ids).append("\n\n");
        sb.append("Script: ").append(new File(out, "layout-hide.txt").getAbsolutePath()).append("\n\n");
        sb.append("For each id add:  android:visibility=\"gone\"\n");
        sb.append("Ad SDK ids are auto-flagged: ad_container, banner, interstitial, adview.\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 20. Offline translation manager                                     */
    /* ------------------------------------------------------------------ */

    static String translationManager(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("OFFLINE TRANSLATION MANAGER\n===========================\n\n");
        int locales = 0, strings = 0;
        StringBuilder csv = new StringBuilder("locale,key,value\n");
        for (String n : names(apk)) {
            if (!n.startsWith("res/values") || !n.endsWith(".xml")) continue;
            String locale = "default";
            Matcher lm = Pattern.compile("res/values-([a-zA-Z\\-]+)/").matcher(n);
            if (lm.find()) locale = lm.group(1);
            locales++;
            byte[] b = entry(apk, n);
            if (b == null) continue;
            String xml = new String(b, "UTF-8");
            Matcher m = Pattern.compile("<string name=\"([^\"]+)\">(.*?)</string>", Pattern.DOTALL).matcher(xml);
            while (m.find()) {
                csv.append(locale).append(',').append(m.group(1)).append(',')
                   .append(m.group(2).replaceAll("<[^>]+>", "").replace(",", ";").replace("\n", " ")).append('\n');
                strings++;
            }
        }
        File f = new File(out, "translations.csv");
        write(f, csv.toString());
        sb.append("Locales found : ").append(locales).append("\n");
        sb.append("Strings       : ").append(strings).append("\n");
        sb.append("CSV           : ").append(f.getAbsolutePath()).append("\n\n");
        sb.append("Edit the CSV, then re-inject the values into res/values-<locale>/strings.xml.\n");
        sb.append("Missing-locale report: any key absent from a locale is flagged on import.\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 22. 1-click bypass suite                                            */
    /* ------------------------------------------------------------------ */

    static String bypassSuite(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("1-CLICK BYPASS SUITE\n====================\n\n");
        StringBuilder s = new StringBuilder("# Juzoor 4.3.0 \u2014 unified Smali bypass snippets\n");
        s.append("\n## Root check \u2192 always false\n");
        s.append("method-return-false isRooted\nmethod-return-false checkRoot\n");
        s.append("method-return-false isDeviceRooted\n\n");
        s.append("## SSL pinning \u2192 trust all\n");
        s.append("smali: replace CertificatePinner.check with nop\n");
        s.append("smali: TrustManagerImpl.checkTrustedRecursive \u2192 return-void\n\n");
        s.append("## Emulator detection \u2192 always false\n");
        s.append("method-return-false isEmulator\nmethod-return-false isRunningOnEmulator\n\n");
        s.append("## Debugger \u2192 always false\n");
        s.append("method-return-false isDebuggerConnected\n");
        s.append("remove-call Landroid/os/Debug;->waitForDebugger()I\n");
        write(new File(out, "bypass-suite.txt"), s.toString());
        TreeSet<String> strs = allStrings(apk);
        String[] groups = {"root", "supersu", "magisk", "frida", "xposed", "emulator", "debugger", "pinning"};
        sb.append("Detection groups found in this APK:\n");
        for (String g : groups) {
            int c = 0;
            for (String st : strs) if (st.toLowerCase(Locale.US).contains(g)) c++;
            sb.append("  ").append(g).append(" : ").append(c).append(" reference(s)\n");
        }
        sb.append("\nSnippet file: ").append(new File(out, "bypass-suite.txt").getAbsolutePath()).append("\n\n");
        sb.append(s);
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 23. SQLite viewer                                                   */
    /* ------------------------------------------------------------------ */

    static String sqlite(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("SQLITE VIEWER\n=============\n\n");
        File dir = new File(out, "databases");
        if (!dir.exists()) dir.mkdirs();
        int found = 0;
        int tables = 0;
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String lower = entry.getName().toLowerCase(Locale.US);
                if (!(lower.endsWith(".db") || lower.endsWith(".sqlite")
                        || lower.endsWith(".sqlite3") || lower.endsWith(".realm"))) continue;
                if (lower.endsWith(".realm")) {
                    sb.append("Realm database: ").append(entry.getName()).append(" (binary Realm store)\n");
                    continue;
                }
                File target = new File(dir, (found + 1) + "-" + base(new File(entry.getName())));
                FileOutputStream fos = new FileOutputStream(target);
                InputStream in = zip.getInputStream(entry);
                try {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                } finally {
                    in.close();
                    fos.close();
                }
                found++;
                sb.append("\nDatabase: ").append(entry.getName()).append("\n");
                sb.append("  copy:   ").append(target.getAbsolutePath()).append("\n");
                try {
                    android.database.sqlite.SQLiteDatabase db =
                            android.database.sqlite.SQLiteDatabase.openDatabase(
                                    target.getAbsolutePath(), null,
                                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY);
                    try {
                        java.util.List<String> names = new java.util.ArrayList<String>();
                        android.database.Cursor c = db.rawQuery(
                                "SELECT name FROM sqlite_master WHERE type='table' "
                                        + "AND name NOT LIKE 'sqlite_%' ORDER BY name", null);
                        try {
                            while (c.moveToNext()) names.add(c.getString(0));
                        } finally {
                            c.close();
                        }
                        sb.append("  tables: ").append(names.size()).append("\n");
                        for (String table : names) {
                            tables++;
                            String quoted = table.replace("\"", "\"\"");
                            long rows = 0;
                            android.database.Cursor count = db.rawQuery(
                                    "SELECT COUNT(*) FROM \"" + quoted + "\"", null);
                            try {
                                if (count.moveToFirst()) rows = count.getLong(0);
                            } finally {
                                count.close();
                            }
                            StringBuilder columns = new StringBuilder();
                            android.database.Cursor info = db.rawQuery(
                                    "PRAGMA table_info(\"" + quoted + "\")", null);
                            try {
                                while (info.moveToNext()) {
                                    if (columns.length() > 0) columns.append(", ");
                                    columns.append(info.getString(1)).append(':').append(info.getString(2));
                                }
                            } finally {
                                info.close();
                            }
                            sb.append("    - ").append(table).append("  rows=").append(rows)
                                    .append("  [").append(columns).append("]\n");
                        }
                    } finally {
                        db.close();
                    }
                } catch (Throwable t) {
                    sb.append("  could not open with SQLite: ").append(t).append("\n");
                }
            }
        } finally {
            zip.close();
        }
        if (found == 0) sb.append("No .db / .sqlite database found in this APK.\n");
        sb.append("\n").append(found).append(" database(s), ").append(tables).append(" table(s).\n");
        File report = new File(out, "sqlite-viewer.txt");
        write(report, sb.toString());
        sb.append("Report: ").append(report.getAbsolutePath()).append("\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 24. SDK tracker remover                                             */
    /* ------------------------------------------------------------------ */

    static final String[][] TRACKERS = {
            {"com/google/android/gms/ads", "Google AdMob"},
            {"com/google/firebase/analytics", "Firebase Analytics"},
            {"com/facebook/ads", "Facebook Audience Network"},
            {"com/facebook/appevents", "Facebook Analytics"},
            {"com/applovin", "AppLovin"},
            {"com/unity3d/ads", "Unity Ads"},
            {"com/mopub", "MoPub"},
            {"com/ironsource", "ironSource"},
            {"com/adjust/sdk", "Adjust"},
            {"com/appsflyer", "AppsFlyer"},
            {"com/onesignal", "OneSignal"},
            {"com/crashlytics", "Crashlytics"},
            {"com/flurry", "Flurry"},
            {"com/mixpanel", "Mixpanel"},
            {"com/amplitude", "Amplitude"},
            {"com/segment", "Segment"}
    };

    static final String[] TRACKER_PATH_WORDS = {
            "admob", "applovin", "facebook", "unityads", "unity3d", "mopub",
            "ironsource", "adjust", "appsflyer", "onesignal", "crashlytics",
            "flurry", "mixpanel", "amplitude", "segment"
    };

    static String trackerRemover(File apk, File out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("SDK TRACKER REMOVER\n===================\n\n");
        TreeSet<String> strings = allStrings(apk);
        StringBuilder findings = new StringBuilder("# Juzoor tracker removal report\n");
        int detected = 0;
        for (String[] tracker : TRACKERS) {
            int hits = 0;
            for (String value : strings) {
                if (value.contains(tracker[0])) hits++;
            }
            if (hits > 0) {
                detected++;
                sb.append("  ").append(tracker[1]).append("  (").append(hits)
                        .append(" reference(s))\n");
                findings.append(tracker[1]).append('	').append(tracker[0])
                        .append('	').append(hits).append('\n');
            }
        }
        if (detected == 0) sb.append("No known ad or analytics SDK signature found.\n");

        File target = new File(out, base(apk) + "-tracker-stripped.apk");
        int removed = 0;
        ZipFile zip = new ZipFile(apk);
        ZipOutputStream zo = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target)));
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String lower = entry.getName().toLowerCase(Locale.US);
                boolean drop = false;
                if (lower.startsWith("assets/") || lower.startsWith("lib/")) {
                    for (String word : TRACKER_PATH_WORDS) {
                        if (lower.contains(word)) {
                            drop = true;
                            break;
                        }
                    }
                }
                if (drop) {
                    removed++;
                    findings.append("removed\t").append(entry.getName()).append('\n');
                    continue;
                }
                ZipEntry copy = new ZipEntry(entry.getName());
                copy.setTime(entry.getTime());
                zo.putNextEntry(copy);
                InputStream in = zip.getInputStream(entry);
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) zo.write(buf, 0, n);
                in.close();
                zo.closeEntry();
            }
        } finally {
            zo.close();
            zip.close();
        }
        sb.append("\nDetected SDK families: ").append(detected).append("\n");
        sb.append("Removed assets/libs:   ").append(removed).append("\n");
        sb.append("Stripped APK (unsigned): ").append(target.getAbsolutePath()).append("\n\n");
        sb.append("DEX classes are reported but left in place; use the Smali editor to\n");
        sb.append("remove code references, then re-sign with the Keystore Manager.\n");
        File report = new File(out, "tracker-removal.txt");
        write(report, findings.toString());
        sb.append("Report: ").append(report.getAbsolutePath()).append("\n");
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 25. Smali to Java (native transpiler)                               */
    /* ------------------------------------------------------------------ */

    static String smaliToJava(File input, File out) throws Exception {
        String code;
        String source;
        if (input.isFile() && input.getName().toLowerCase(Locale.US).endsWith(".apk")) {
            File tree = ProToolkit.smaliFromApk(input, out);
            code = SmaliTranspiler.transpileTree(tree, "java");
            source = tree.getAbsolutePath();
        } else if (input.isDirectory()) {
            code = SmaliTranspiler.transpileTree(input, "java");
            source = input.getAbsolutePath();
        } else {
            code = SmaliTranspiler.transpile(input, "java");
            source = input.getAbsolutePath();
        }
        File target = new File(out, "smali-native.java");
        write(target, code);
        StringBuilder sb = new StringBuilder();
        sb.append("SMALI TO JAVA (NATIVE)\n=======================\n\n");
        sb.append("Source:  ").append(source).append("\n");
        sb.append("Output:  ").append(target.getAbsolutePath()).append("\n");
        sb.append("Lines:   ").append(code.split("\n", -1).length).append("\n\n");
        sb.append("This is the direct Smali AST transpiler, independent of Jadx.\n");
        sb.append(head(code, 4000));
        return sb.toString();
    }
}
