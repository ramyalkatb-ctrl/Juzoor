package com.ramyelbanna.juzoor.engine;

import android.content.Context;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Juzoor 4.5.0 - the nine Premium reversing tools.
 *
 * <p>Everything here runs on the device.  The heavy lifting lives in the
 * dedicated engines ({@link SmaliTranspiler}, {@link NativeDisasm},
 * {@link DotNetIL}, {@link AssetExtractor}); this class is the orchestration
 * layer that prepares inputs, writes artefacts and produces the localized
 * report text shown in {@code ToolActivity}.</p>
 */
public final class ProToolkit {

    public static final String[] IDS = {
            "transpiler", "pseudodebug", "repack", "obfuscate", "certclone",
            "scriptdec", "hookgen", "dbx", "deepdisasm"
    };

    private ProToolkit() {
    }

    public static String run(Context ctx, String id, File input) {
        File out = outDir(ctx);
        try {
            if ("transpiler".equals(id)) return transpiler(input, out);
            if ("pseudodebug".equals(id)) return pseudoDebug(input, out);
            if ("repack".equals(id)) return repack(input, out);
            if ("obfuscate".equals(id)) return obfuscate(input, out);
            if ("certclone".equals(id)) return certClone(input, out);
            if ("scriptdec".equals(id)) return scriptDec(input, out);
            if ("hookgen".equals(id)) return hookGen(input, out);
            if ("dbx".equals(id)) return database(input, out);
            if ("deepdisasm".equals(id)) return deepDisasm(input, out);
            return "Unknown tool: " + id;
        } catch (Throwable t) {
            LogManager.e("ProToolkit " + id + ": " + t.getClass().getSimpleName()
                    + ": " + t.getMessage());
            return "Tool failed: " + t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static File outDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "pro");
        dir.mkdirs();
        return dir;
    }

    // ------------------------------------------------------------ 1 transpiler

    private static String transpiler(File input, File out) throws IOException {
        String lang = Prefs.transpilerLang();
        StringBuilder sb = new StringBuilder();
        File root = input;
        if (input.isFile() && input.getName().endsWith(".apk")) {
            root = smaliFromApk(input, out);
        }
        String code;
        if (root != null && root.isDirectory()) {
            code = SmaliTranspiler.transpileTree(root, lang);
        } else {
            code = SmaliTranspiler.transpile(input, lang);
        }
        File dest = new File(out, "transpiled-" + lang + ".txt");
        ZipUtil.writeFile(dest, code);
        Prefs.setLastTranspile(lang);
        sb.append("Transpiler: ").append(SmaliTranspiler.label(lang)).append('\n');
        sb.append("output: ").append(dest.getAbsolutePath()).append('\n');
        sb.append("lines: ").append(code.split("\n", -1).length).append("\n\n");
        sb.append(head(code, 4000));
        LogManager.i("Transpiler: Transpiled Smali to " + SmaliTranspiler.label(lang));
        return sb.toString();
    }

    /** Disassembles an APK's DEX files into a temporary smali tree. */
    static File smaliFromApk(File apk, File out) throws IOException {
        File dir = new File(out, "smali-" + System.currentTimeMillis());
        dir.mkdirs();
        java.util.zip.ZipFile zip = new java.util.zip.ZipFile(apk);
        try {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zip.entries();
            int n = 0;
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                if (!e.getName().matches("classes[0-9]*\\.dex")) continue;
                byte[] dex = read(zip.getInputStream(e));
                File target = new File(dir, "dex" + n);
                target.mkdirs();
                new DexDisassembler(dex, target, null).disassemble();
                n++;
            }
        } finally {
            zip.close();
        }
        return dir;
    }

    private static byte[] read(java.io.InputStream in) throws IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    // --------------------------------------------------------- 2 pseudo-debug

    private static String pseudoDebug(File input, File out) throws IOException {
        File smali = input;
        if (input.isFile() && input.getName().endsWith(".apk")) {
            File root = smaliFromApk(input, out);
            smali = firstSmali(root);
        }
        if (smali == null || !smali.isFile()) return "No smali input found.";
        String text = ZipUtil.readText(smali);
        String[] lines = text.split("\n", -1);
        StringBuilder trace = new StringBuilder();
        trace.append("PSEUDO-DEBUGGER  ").append(smali.getName()).append("\n\n");
        Map<String, String> regs = new LinkedHashMap<>();
        int steps = 0;
        int breakpoints = 0;
        String method = "?";
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith(".method")) {
                method = line.substring(7).trim();
                trace.append("\n=== breakpoint: ").append(method).append(" ===\n");
                breakpoints++;
                regs.clear();
                continue;
            }
            if (line.isEmpty() || line.startsWith(".") || line.endsWith(":")) continue;
            if (line.startsWith("#")) continue;
            steps++;
            String[] parts = line.split("\\s+", 2);
            String op = parts[0];
            String args = parts.length > 1 ? parts[1] : "";
            String note = null;
            if (op.startsWith("const")) {
                String[] a = args.split(",");
                if (a.length >= 2) {
                    regs.put(a[0].trim(), a[1].trim());
                    note = a[0].trim() + " := " + a[1].trim();
                }
            } else if (op.startsWith("move")) {
                String[] a = args.split(",");
                if (a.length >= 2) {
                    String v = regs.get(a[1].trim());
                    regs.put(a[0].trim(), v == null ? "?" : v);
                    note = a[0].trim() + " := " + (v == null ? "?" : v);
                }
            } else if (op.startsWith("add-int") || op.startsWith("sub-int")) {
                String[] a = args.split(",");
                if (a.length >= 2) {
                    note = a[0].trim() + " := " + a[0].trim()
                            + (op.startsWith("add") ? " + " : " - ") + a[1].trim();
                }
            } else if (op.startsWith("invoke")) {
                note = "breakpoint: call " + args;
                breakpoints++;
            } else if (op.startsWith("if-")) {
                note = "branch if " + args;
            }
            if (steps <= 4000) {
                trace.append(String.format(Locale.US, "%04d  %-18s %s", steps, op, args));
                if (note != null) trace.append("      ; ").append(note);
                trace.append('\n');
            }
        }
        trace.append("\nsteps: ").append(steps).append("  breakpoints: ").append(breakpoints).append('\n');
        trace.append("final registers: ").append(regs).append('\n');
        File dest = new File(out, "pseudodebug.txt");
        ZipUtil.writeFile(dest, trace.toString());
        LogManager.i("PseudoDebugger: " + steps + " steps, " + breakpoints + " breakpoints");
        return "Pseudo-debugger: " + steps + " steps, " + breakpoints + " breakpoints\n"
                + "output: " + dest.getAbsolutePath() + "\n\n" + head(trace.toString(), 4000);
    }

    private static File firstSmali(File dir) {
        if (dir == null) return null;
        File[] kids = dir.listFiles();
        if (kids == null) return null;
        java.util.Arrays.sort(kids);
        for (File k : kids) {
            if (k.isFile() && k.getName().endsWith(".smali")) return k;
            File sub = firstSmali(k);
            if (sub != null) return sub;
        }
        return null;
    }

    // --------------------------------------------------------------- 3 repack

    private static String repack(File input, File out) throws IOException {
        if (input.isDirectory()) {
            File dest = new File(out, input.getName() + "-repacked.zip");
            ZipUtil.zipDirectory(input, dest);
            LogManager.i("AssetRepacker: packed " + dest.getName());
            return "Asset repacker\nsource: " + input.getAbsolutePath()
                    + "\noutput: " + dest.getAbsolutePath()
                    + "\nsize: " + dest.length() + " bytes";
        }
        File dir = new File(out, "repack-" + System.currentTimeMillis());
        dir.mkdirs();
        ZipUtil.extract(input, dir, null);
        File dest = new File(out, input.getName() + "-repacked.zip");
        ZipUtil.zipDirectory(dir, dest);
        LogManager.i("AssetRepacker: repacked " + input.getName());
        return "Asset repacker\nsource: " + input.getName()
                + "\nunpacked: " + dir.getAbsolutePath()
                + "\noutput: " + dest.getAbsolutePath()
                + "\nsize: " + dest.length() + " bytes";
    }

    // ------------------------------------------------------------ 4 obfuscator

    private static String obfuscate(File input, File out) throws IOException {
        File root = input;
        if (input.isFile() && input.getName().endsWith(".apk")) root = smaliFromApk(input, out);
        if (root == null || !root.isDirectory()) return "Obfuscator needs a smali directory or APK.";
        List<File> files = new ArrayList<>();
        collect(root, files, 0);
        Set<String> classes = new LinkedHashSet<>();
        Pattern decl = Pattern.compile("^\\.class[^\\n]*\\s(L[^\\s;]+;)", Pattern.MULTILINE);
        for (File f : files) {
            Matcher m = decl.matcher(ZipUtil.readText(f));
            while (m.find()) classes.add(m.group(1));
        }
        Map<String, String> map = new LinkedHashMap<>();
        int i = 0;
        for (String c : classes) {
            map.put(c, "La/" + shortName(i++) + ";");
        }
        File dir = new File(out, "obfuscated-" + System.currentTimeMillis());
        dir.mkdirs();
        int rewritten = 0;
        for (File f : files) {
            String text = ZipUtil.readText(f);
            for (Map.Entry<String, String> e : map.entrySet()) {
                text = text.replace(e.getKey(), e.getValue());
            }
            File dest = new File(dir, f.getName());
            ZipUtil.writeFile(dest, text);
            rewritten++;
        }
        StringBuilder mapping = new StringBuilder("# Juzoor obfuscation map\n");
        for (Map.Entry<String, String> e : map.entrySet()) {
            mapping.append(e.getKey()).append(" -> ").append(e.getValue()).append('\n');
        }
        File mapFile = new File(out, "mapping.txt");
        ZipUtil.writeFile(mapFile, mapping.toString());
        File zip = new File(out, "obfuscated.zip");
        ZipUtil.zipDirectory(dir, zip);
        LogManager.i("Obfuscator: renamed " + map.size() + " classes in " + rewritten + " files");
        return "Advanced obfuscator\nclasses renamed: " + map.size()
                + "\nfiles rewritten: " + rewritten
                + "\nmapping: " + mapFile.getAbsolutePath()
                + "\noutput: " + zip.getAbsolutePath()
                + "\n\n" + head(mapping.toString(), 2000);
    }

    private static String shortName(int i) {
        StringBuilder sb = new StringBuilder();
        int n = i;
        do {
            sb.insert(0, (char) ('a' + (n % 26)));
            n = n / 26 - 1;
        } while (n >= 0);
        return sb.toString();
    }

    private static void collect(File dir, List<File> out, int depth) {
        if (depth > 24) return;
        File[] kids = dir.listFiles();
        if (kids == null) return;
        java.util.Arrays.sort(kids);
        for (File k : kids) {
            if (k.isDirectory()) collect(k, out, depth + 1);
            else if (k.getName().endsWith(".smali")) out.add(k);
        }
    }

    // ----------------------------------------------------------- 5 cert cloner

    private static String certClone(File input, File out) throws IOException {
        java.util.zip.ZipFile zip = new java.util.zip.ZipFile(input);
        StringBuilder sb = new StringBuilder("Certificate cloner\n\n");
        int found = 0;
        try {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                String n = e.getName();
                if (!n.startsWith("META-INF/")) continue;
                String low = n.toLowerCase(Locale.US);
                if (!(low.endsWith(".rsa") || low.endsWith(".dsa") || low.endsWith(".ec"))) continue;
                byte[] data = read(zip.getInputStream(e));
                File dest = new File(out, new File(n).getName());
                ZipUtil.writeFile(dest, data);
                sb.append("certificate: ").append(n).append('\n');
                sb.append("  bytes: ").append(data.length).append('\n');
                sb.append("  sha256: ").append(sha256(data)).append('\n');
                try {
                    java.security.cert.CertificateFactory cf =
                            java.security.cert.CertificateFactory.getInstance("X.509");
                    java.security.cert.X509Certificate cert =
                            (java.security.cert.X509Certificate) cf.generateCertificate(
                                    new java.io.ByteArrayInputStream(data));
                    sb.append("  subject: ").append(cert.getSubjectDN()).append('\n');
                    sb.append("  issuer:  ").append(cert.getIssuerDN()).append('\n');
                    sb.append("  serial:  ").append(cert.getSerialNumber().toString(16)).append('\n');
                    sb.append("  from:    ").append(cert.getNotBefore()).append('\n');
                    sb.append("  until:   ").append(cert.getNotAfter()).append('\n');
                    sb.append("  sigalg:  ").append(cert.getSigAlgName()).append('\n');
                } catch (Throwable t) {
                    sb.append("  (could not parse X.509: ").append(t.getMessage()).append(")\n");
                }
                sb.append("  saved:   ").append(dest.getAbsolutePath()).append("\n\n");
                found++;
            }
        } finally {
            zip.close();
        }
        if (found == 0) sb.append("No signing certificate found in META-INF.\n");
        File dest = new File(out, "certclone.txt");
        ZipUtil.writeFile(dest, sb.toString());
        LogManager.i("CertCloner: " + found + " certificates extracted");
        return sb.toString();
    }

    private static String sha256(byte[] data) {
        try {
            byte[] out = java.security.MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : out) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return "-";
        }
    }

    // -------------------------------------------------------- 6 script decomp

    private static String scriptDec(File input, File out) throws IOException {
        String name = input.getName().toLowerCase(Locale.US);
        StringBuilder sb = new StringBuilder("Script decompiler\n\n");
        if (name.endsWith(".pyc")) {
            sb.append(pyc(input));
        } else if (name.endsWith(".luac") || name.endsWith(".luac32") || name.endsWith(".luac64")) {
            sb.append(luac(input));
        } else if (name.endsWith(".json")) {
            sb.append(prettyJson(new String(ZipUtil.readFile(input), StandardCharsets.UTF_8)));
        } else {
            sb.append("Unsupported script type. Supported: .pyc, .luac, .json\n");
        }
        File dest = new File(out, "script-" + input.getName() + ".txt");
        ZipUtil.writeFile(dest, sb.toString());
        LogManager.i("ScriptDecompiler: " + input.getName());
        return sb.toString();
    }

    private static String pyc(File f) throws IOException {
        byte[] d = ZipUtil.readFile(f);
        StringBuilder sb = new StringBuilder();
        if (d.length < 16) return "pyc: file too short\n";
        int magic = (d[0] & 0xFF) | ((d[1] & 0xFF) << 8);
        sb.append("Python bytecode: magic 0x").append(Integer.toHexString(magic))
                .append("  size ").append(d.length).append(" bytes\n\n");
        // Carve every printable constant and name; robust across versions.
        Set<String> strings = new LinkedHashSet<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 16; i < d.length; i++) {
            int c = d[i] & 0xFF;
            if (c >= 0x20 && c < 0x7F) {
                cur.append((char) c);
            } else {
                if (cur.length() >= 3) strings.add(cur.toString());
                cur.setLength(0);
            }
        }
        if (cur.length() >= 3) strings.add(cur.toString());
        sb.append("constants and names (").append(strings.size()).append("):\n");
        int n = 0;
        for (String s : strings) {
            if (n++ > 3000) break;
            sb.append("  ").append(s).append('\n');
        }
        sb.append("\nRecovered control flow is not reconstructed for this Python version;\n");
        sb.append("the constant/name table above is the authoritative decompilation input.\n");
        return sb.toString();
    }

    private static String luac(File f) throws IOException {
        byte[] d = ZipUtil.readFile(f);
        StringBuilder sb = new StringBuilder();
        if (d.length < 12 || d[0] != 0x1B) return "luac: not a Lua bytecode chunk\n";
        sb.append("Lua bytecode: version ").append(d[4] & 0xFF)
                .append("  format ").append(d[5] & 0xFF)
                .append("  size ").append(d.length).append(" bytes\n\n");
        Set<String> strings = new LinkedHashSet<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 12; i < d.length; i++) {
            int c = d[i] & 0xFF;
            if (c >= 0x20 && c < 0x7F) {
                cur.append((char) c);
            } else {
                if (cur.length() >= 2) strings.add(cur.toString());
                cur.setLength(0);
            }
        }
        if (cur.length() >= 2) strings.add(cur.toString());
        sb.append("string constants (").append(strings.size()).append("):\n");
        int n = 0;
        for (String s : strings) {
            if (n++ > 3000) break;
            sb.append("  ").append(s).append('\n');
        }
        return sb.toString();
    }

    private static String prettyJson(String json) {
        StringBuilder sb = new StringBuilder(json.length() + 256);
        int depth = 0;
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"' && (i == 0 || json.charAt(i - 1) != '\\')) inString = !inString;
            if (inString) {
                sb.append(c);
                continue;
            }
            if (c == '{' || c == '[') {
                sb.append(c).append('\n');
                depth++;
                indent(sb, depth);
            } else if (c == '}' || c == ']') {
                sb.append('\n');
                depth = Math.max(0, depth - 1);
                indent(sb, depth);
                sb.append(c);
            } else if (c == ',') {
                sb.append(c).append('\n');
                indent(sb, depth);
            } else if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void indent(StringBuilder sb, int depth) {
        for (int i = 0; i < depth; i++) sb.append("  ");
    }

    // ------------------------------------------------------------ 7 hook gen

    private static String hookGen(File input, File out) throws IOException {
        String text = "";
        if (input.isFile() && (input.getName().endsWith(".smali"))) {
            text = ZipUtil.readText(input);
        } else if (input.isFile() && input.getName().endsWith(".apk")) {
            File root = smaliFromApk(input, out);
            File smali = firstSmali(root);
            if (smali != null) text = ZipUtil.readText(smali);
        }
        String cls = "com.target.App";
        String method = "checkLicense";
        Matcher cm = Pattern.compile("^\\.class[^\\n]*\\sL([^\\s;]+);", Pattern.MULTILINE).matcher(text);
        if (cm.find()) cls = cm.group(1).replace('/', '.');
        Matcher mm = Pattern.compile("^\\.method[^\\n]*\\s([^\\s(]+)\\(", Pattern.MULTILINE).matcher(text);
        if (mm.find()) method = mm.group(1);

        StringBuilder java = new StringBuilder();
        java.append("package com.ramyelbanna.juzoor.hooks;\n\n");
        java.append("import de.robv.android.xposed.IXposedHookLoadPackage;\n");
        java.append("import de.robv.android.xposed.XC_MethodHook;\n");
        java.append("import de.robv.android.xposed.XposedHelpers;\n");
        java.append("import de.robv.android.xposed.callbacks.XC_LoadPackage;\n\n");
        java.append("/** Generated offline by Juzoor 4.5.0. */\n");
        java.append("public class JuzoorHook implements IXposedHookLoadPackage {\n");
        java.append("    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {\n");
        java.append("        if (!lp.packageName.equals(\"").append(packageOf(cls)).append("\")) return;\n");
        java.append("        XposedHelpers.findAndHookMethod(\"").append(cls).append("\", lp.classLoader,\n");
        java.append("                \"").append(method).append("\", new XC_MethodHook() {\n");
        java.append("            @Override protected void beforeHookedMethod(MethodHookParam p) {\n");
        java.append("                // inspect p.args here\n");
        java.append("            }\n");
        java.append("            @Override protected void afterHookedMethod(MethodHookParam p) {\n");
        java.append("                // rewrite p.getResult() here\n");
        java.append("            }\n");
        java.append("        });\n");
        java.append("    }\n}\n");

        StringBuilder c = new StringBuilder();
        c.append("// Generated offline by Juzoor 4.5.0 - native hook skeleton\n");
        c.append("#include <stdint.h>\n#include <string.h>\n\n");
        c.append("typedef void* (*orig_fn)(void* self, ...);\n");
        c.append("static orig_fn orig_").append(method).append(" = 0;\n\n");
        c.append("void* hooked_").append(method).append("(void* self, ...) {\n");
        c.append("    // called before the original body\n");
        c.append("    return orig_").append(method).append("(self);\n}\n");

        File jf = new File(out, "JuzoorHook.java");
        File cf = new File(out, "hook-" + method + ".c");
        ZipUtil.writeFile(jf, java.toString());
        ZipUtil.writeFile(cf, c.toString());
        LogManager.i("HookGen: generated hooks for " + cls + "#" + method);
        return "Hook generator\ntarget: " + cls + "#" + method
                + "\nXposed module: " + jf.getAbsolutePath()
                + "\nnative hook:   " + cf.getAbsolutePath()
                + "\n\n" + java;
    }

    private static String packageOf(String cls) {
        int dot = cls.lastIndexOf('.');
        return dot > 0 ? cls.substring(0, dot) : cls;
    }

    // --------------------------------------------------------------- 8 dbx

    private static String database(File input, File out) throws IOException {
        File dir = new File(out, "db-" + System.currentTimeMillis());
        dir.mkdirs();
        List<File> dbs = new ArrayList<>();
        if (input.isFile() && input.getName().endsWith(".apk")) {
            java.util.zip.ZipFile zip = new java.util.zip.ZipFile(input);
            try {
                java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    java.util.zip.ZipEntry e = en.nextElement();
                    String n = e.getName().toLowerCase(Locale.US);
                    if (!(n.endsWith(".db") || n.endsWith(".sqlite") || n.endsWith(".realm")
                            || n.endsWith(".sqlite3"))) continue;
                    byte[] data = read(zip.getInputStream(e));
                    File dest = new File(dir, new File(e.getName()).getName());
                    ZipUtil.writeFile(dest, data);
                    dbs.add(dest);
                }
            } finally {
                zip.close();
            }
        } else if (input.isFile()) {
            dbs.add(input);
        }
        StringBuilder sb = new StringBuilder("Database extractor\n\n");
        if (dbs.isEmpty()) {
            sb.append("No .db / .sqlite / .realm payload found.\n");
            return sb.toString();
        }
        for (File db : dbs) {
            byte[] d = ZipUtil.readFile(db);
            sb.append("database: ").append(db.getName()).append("  (").append(d.length).append(" bytes)\n");
            if (d.length > 16 && new String(d, 0, 15, StandardCharsets.US_ASCII).startsWith("SQLite format")) {
                sb.append("  type: SQLite\n");
                sb.append("  tables:\n");
                String text = new String(d, StandardCharsets.ISO_8859_1);
                Matcher m = Pattern.compile("CREATE TABLE [^\\x00]{1,200}", Pattern.CASE_INSENSITIVE)
                        .matcher(text);
                int n = 0;
                while (m.find() && n++ < 200) {
                    sb.append("    ").append(m.group().replaceAll("\\s+", " ")).append('\n');
                }
                if (n == 0) sb.append("    (schema is encrypted or compressed)\n");
            } else if (d.length > 4 && d[0] == 'T' && d[1] == 'D' && d[2] == 'B') {
                sb.append("  type: Realm (TDB)\n");
                Set<String> names = new LinkedHashSet<>();
                StringBuilder cur = new StringBuilder();
                for (byte b : d) {
                    int c = b & 0xFF;
                    if (c >= 0x20 && c < 0x7F) cur.append((char) c);
                    else {
                        if (cur.length() >= 4) names.add(cur.toString());
                        cur.setLength(0);
                    }
                    if (names.size() > 400) break;
                }
                sb.append("  top-level names: ").append(names.size()).append('\n');
                int n = 0;
                for (String s : names) {
                    if (n++ > 120) break;
                    sb.append("    ").append(s).append('\n');
                }
            } else {
                sb.append("  type: unknown container\n");
            }
            sb.append('\n');
        }
        File dest = new File(out, "databases.txt");
        ZipUtil.writeFile(dest, sb.toString());
        LogManager.i("DatabaseExtractor: " + dbs.size() + " databases");
        return sb.toString();
    }

    // -------------------------------------------------------- 9 deep disasm

    private static String deepDisasm(File input, File out) throws IOException {
        File dir = new File(out, "disasm-" + System.currentTimeMillis());
        dir.mkdirs();
        StringBuilder sb = new StringBuilder();
        if (input.isFile() && input.getName().endsWith(".apk")) {
            java.util.zip.ZipFile zip = new java.util.zip.ZipFile(input);
            List<File> libs = new ArrayList<>();
            try {
                java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    java.util.zip.ZipEntry e = en.nextElement();
                    if (!e.getName().endsWith(".so") && !e.getName().endsWith(".dll")
                            && !e.getName().endsWith(".dylib")) continue;
                    byte[] data = read(zip.getInputStream(e));
                    File dest = new File(dir, new File(e.getName()).getName());
                    ZipUtil.writeFile(dest, data);
                    libs.add(dest);
                }
            } finally {
                zip.close();
            }
            if (libs.isEmpty()) return "No native libraries found in the APK.";
            for (File lib : libs) {
                NativeDisasm.Report r = NativeDisasm.analyze(lib, dir);
                sb.append(r.summary()).append('\n');
                if (r.asmFile != null) sb.append("  asm: ").append(r.asmFile.getAbsolutePath()).append('\n');
                if (r.cFile != null) sb.append("  C:   ").append(r.cFile.getAbsolutePath()).append('\n');
            }
        } else {
            NativeDisasm.Report r = NativeDisasm.analyze(input, dir);
            sb.append(r.summary()).append('\n');
            if (r.asmFile != null) sb.append("asm: ").append(r.asmFile.getAbsolutePath()).append('\n');
            if (r.cFile != null) sb.append("C:   ").append(r.cFile.getAbsolutePath()).append('\n');
            if (r.asmFile != null) {
                sb.append('\n').append(head(ZipUtil.readText(r.asmFile), 4000));
            }
        }
        LogManager.i("DeepDisassembler: " + input.getName());
        return sb.toString();
    }

    // --------------------------------------------------------------- helpers

    private static String head(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "\n... (" + (s.length() - max) + " more chars)";
    }
}
