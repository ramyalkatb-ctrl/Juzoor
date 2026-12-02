package com.ramyelbanna.juzoor.engine;

import android.content.Context;

import com.ramyelbanna.juzoor.core.KeystoreUtil;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Juzoor 5.2.0 - the five new Premium offline engines.
 *
 * <p>All methods are local transformations: they read an APK (or a ZIP of
 * replacement resources), write a signed copy with {@link Repackager} and
 * return a human-readable report.  The Smali string obfuscator additionally
 * disassembles the APK, encrypts string literals and injects a self-contained
 * Smali decoder class so the resulting tree can be rebuilt with apktool.</p>
 */
final class PremiumV520 {

    private static final String HELPER_TYPE = "Lcom/juzoor/obf/StringVault;";
    private static final String HELPER_PATH = "com/juzoor/obf/StringVault.smali";
    private static final int XOR_KEY = 0x5A;
    private static final Pattern CONST_STRING = Pattern.compile(
            "^(\\s*)const-string(?:/jumbo)?\\s+([vp]\\d+)\\s*,\\s*\"(.*)\"\\s*$");

    private PremiumV520() {
    }

    /* ------------------------------------------------------------------ */
    /* 1. Smali string obfuscator                                         */
    /* ------------------------------------------------------------------ */

    static String obfuscateStrings(File apk, File out) throws Exception {
        Transform.preview.setLength(0);
        File tree = ProToolkit.smaliFromApk(apk, out);
        List<File> files = new ArrayList<>();
        collectSmali(tree, files);
        if (files.isEmpty()) return "Smali string obfuscator\nNo Smali classes were recovered.";

        int changedFiles = 0;
        int changedStrings = 0;
        for (File file : files) {
            Transform result = transform(file);
            changedFiles += result.files;
            changedStrings += result.strings;
        }
        if (changedStrings == 0) {
            return "Smali string obfuscator\nNo const-string literal could be encrypted.";
        }

        // Put the helper inside the first recovered dex folder, not beside the
        // dex0/dex1 roots, so apktool sees it as part of a Smali root.
        File helperRoot = tree;
        File[] children = tree.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory() && child.getName().startsWith("dex")) {
                    helperRoot = child;
                    break;
                }
            }
        }
        File helper = new File(helperRoot, HELPER_PATH);
        File parent = helper.getParentFile();
        if (parent != null) parent.mkdirs();
        ZipUtil.writeFile(helper, helperSmali());

        File zip = new File(out, "smali-obfuscated-" + System.currentTimeMillis() + ".zip");
        ZipUtil.zipDirectory(tree, zip);
        StringBuilder sb = new StringBuilder();
        sb.append("SMALI STRING OBFUSCATOR\n========================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Classes:        ").append(files.size()).append('\n');
        sb.append("Files changed:  ").append(changedFiles).append('\n');
        sb.append("Strings encrypted: ").append(changedStrings).append('\n');
        sb.append("Helper class:   ").append(HELPER_TYPE).append('\n');
        sb.append("Project tree:   ").append(tree.getAbsolutePath()).append('\n');
        sb.append("ZIP:            ").append(zip.getAbsolutePath()).append("\n\n");
        sb.append("Each literal is XOR-encrypted (key 0x5A) and hex encoded. The helper\n");
        sb.append("decodes it at runtime through java.lang.String(byte[], UTF-8). Rebuild\n");
        sb.append("the APK with apktool or your normal Smali build pipeline.\n\n");
        sb.append("First 40 rewritten literals:\n");
        sb.append(Transform.preview.toString());
        LogManager.s("PremiumV520: encrypted " + changedStrings + " Smali strings in "
                + changedFiles + " files");
        return sb.toString();
    }

    static final class Transform {
        static final StringBuilder preview = new StringBuilder();
        int files;
        int strings;
    }

    /**
     * Rewrites every {@code const-string} into the same destination register:
     * encoded literal -> helper call -> move-result-object. No extra register
     * is allocated, so methods using {@code .registers} (the disassembler's
     * default) and {@code .locals} are both safe.
     */
    static Transform transform(File file) throws IOException {
        Transform result = new Transform();
        String text = ZipUtil.readText(file);
        String[] lines = text.split("\n", -1);
        List<String> out = new ArrayList<>(lines.length + 32);
        int i = 0;
        boolean changed = false;
        while (i < lines.length) {
            String line = lines[i];
            if (!line.trim().startsWith(".method")) {
                out.add(line);
                i++;
                continue;
            }
            int end = i;
            while (end < lines.length && !lines[end].trim().equals(".end method")) end++;
            if (end >= lines.length) {
                out.add(line);
                i++;
                continue;
            }
            List<String> method = new ArrayList<>(Arrays.asList(lines).subList(i, end + 1));
            int encoded = 0;
            for (int j = 0; j < method.size(); j++) {
                String raw = method.get(j);
                Matcher matcher = CONST_STRING.matcher(raw);
                if (!matcher.matches()) continue;
                String literal = unescape(matcher.group(3));
                if (literal == null || literal.length() < 3 || literal.startsWith("JZ:")) continue;
                String hex = encrypt(literal);
                String indent = matcher.group(1);
                String dest = matcher.group(2);
                method.set(j, indent + "const-string " + dest + ", \"" + hex + "\"\n"
                        + indent + "invoke-static {" + dest + "}, " + HELPER_TYPE
                        + "->d(Ljava/lang/String;)Ljava/lang/String;\n"
                        + indent + "move-result-object " + dest);
                encoded++;
                if (Transform.preview.length() < 4000) {
                    Transform.preview.append("  ").append(dest).append("  ")
                            .append(literal.length() > 40 ? literal.substring(0, 40) + "..." : literal)
                            .append('\n');
                }
            }
            if (encoded > 0) {
                result.strings += encoded;
                result.files = 1;
                changed = true;
            }
            out.addAll(method);
            i = end + 1;
        }
        if (changed) {
            StringBuilder joined = new StringBuilder(text.length() + 256);
            for (int j = 0; j < out.size(); j++) {
                if (j > 0) joined.append('\n');
                joined.append(out.get(j));
            }
            ZipUtil.writeFile(file, joined.toString());
        }
        return result;
    }

    static String unescape(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\') {
                out.append(c);
                continue;
            }
            if (++i >= value.length()) return null;
            char esc = value.charAt(i);
            switch (esc) {
                case '"': out.append('"'); break;
                case '\\': out.append('\\'); break;
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case 'u':
                    if (i + 4 >= value.length()) return null;
                    try {
                        out.append((char) Integer.parseInt(value.substring(i + 1, i + 5), 16));
                    } catch (NumberFormatException e) {
                        return null;
                    }
                    i += 4;
                    break;
                default:
                    return null;
            }
        }
        return out.toString();
    }

    static String encrypt(String literal) {
        byte[] data = literal.getBytes(StandardCharsets.UTF_8);
        StringBuilder hex = new StringBuilder(data.length * 2);
        for (byte b : data) {
            hex.append(String.format(Locale.US, "%02X", (b & 0xFF) ^ XOR_KEY));
        }
        return hex.toString();
    }

    private static String helperSmali() {
        return ".class public final Lcom/juzoor/obf/StringVault;\n"
                + ".super Ljava/lang/Object;\n\n"
                + ".method private constructor <init>()V\n"
                + "    .locals 0\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    return-void\n"
                + ".end method\n\n"
                + ".method public static d(Ljava/lang/String;)Ljava/lang/String;\n"
                + "    .locals 8\n"
                + "    invoke-virtual {p0}, Ljava/lang/String;->length()I\n"
                + "    move-result v0\n"
                + "    div-int/lit8 v1, v0, 0x2\n"
                + "    new-array v2, v1, [B\n"
                + "    const/4 v3, 0x0\n"
                + "    :loop\n"
                + "    if-ge v3, v1, :done\n"
                + "    mul-int/lit8 v4, v3, 0x2\n"
                + "    invoke-virtual {p0, v4}, Ljava/lang/String;->charAt(I)C\n"
                + "    move-result v4\n"
                + "    const/16 v5, 0x10\n"
                + "    invoke-static {v4, v5}, Ljava/lang/Character;->digit(CI)I\n"
                + "    move-result v4\n"
                + "    mul-int/lit8 v4, v4, 0x10\n"
                + "    add-int/lit8 v6, v3, 0x1\n"
                + "    mul-int/lit8 v6, v6, 0x2\n"
                + "    invoke-virtual {p0, v6}, Ljava/lang/String;->charAt(I)C\n"
                + "    move-result v6\n"
                + "    invoke-static {v6, v5}, Ljava/lang/Character;->digit(CI)I\n"
                + "    move-result v6\n"
                + "    add-int/2addr v4, v6\n"
                + "    xor-int/lit8 v4, v4, 0x5a\n"
                + "    int-to-byte v4, v4\n"
                + "    aput-byte v4, v2, v3\n"
                + "    add-int/lit8 v3, v3, 0x1\n"
                + "    goto :loop\n"
                + "    :done\n"
                + "    :try_start\n"
                + "    new-instance v4, Ljava/lang/String;\n"
                + "    sget-object v5, Ljava/nio/charset/StandardCharsets;->UTF_8:Ljava/nio/charset/Charset;\n"
                + "    invoke-direct {v4, v2, v5}, Ljava/lang/String;-><init>([BLjava/nio/charset/Charset;)V\n"
                + "    :try_end\n"
                + "    .catch Ljava/lang/Exception; {:try_start .. :try_end} :catch\n"
                + "    return-object v4\n"
                + "    :catch\n"
                + "    move-exception v4\n"
                + "    const/4 v4, 0x0\n"
                + "    return-object v4\n"
                + ".end method\n";
    }

    private static void collectSmali(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File file : children) {
            if (file.isDirectory()) collectSmali(file, out);
            else if (file.getName().endsWith(".smali")) out.add(file);
        }
    }

    /* ------------------------------------------------------------------ */
    /* 2. Asset injector                                                  */
    /* ------------------------------------------------------------------ */

    static String injectAsset(Context ctx, File apk, File payload, String target,
                              File out) throws Exception {
        if (payload == null || !payload.isFile()) throw new IOException("Payload file not found");
        if (target == null || target.trim().isEmpty()) target = "assets/" + payload.getName();
        target = target.trim().replace('\\', '/');
        while (target.startsWith("/")) target = target.substring(1);
        if (target.contains("..")) throw new IOException("Unsafe asset path");
        if (!target.startsWith("assets/")) target = "assets/" + target;
        if (target.endsWith("/")) throw new IOException("Target must be a file path");

        byte[] data = readFile(payload);
        Repackager.Options options = options(ctx);
        options.replacements.put(target, data);
        File output = new File(out, "with-asset-" + System.currentTimeMillis() + ".apk");
        Repackager.Result result = Repackager.run(apk, output, options, null);
        if (!result.success) throw new IOException(result.error);

        StringBuilder sb = new StringBuilder();
        sb.append("ASSET INJECTOR\n==============\n\n");
        sb.append("APK:      ").append(apk.getName()).append('\n');
        sb.append("Payload:  ").append(payload.getName()).append(" (")
                .append(data.length).append(" bytes)\n");
        sb.append("Target:   ").append(target).append('\n');
        sb.append("Output:   ").append(output.getAbsolutePath()).append('\n');
        sb.append("Signing:  ").append(result.signature).append("\n\n");
        sb.append("The payload is stored byte-for-byte. Existing assets with the same\n");
        sb.append("path are replaced; new paths are appended to the archive.\n");
        LogManager.s("PremiumV520: injected " + target + " into " + output.getName());
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 3. Xposed module generator                                         */
    /* ------------------------------------------------------------------ */

    static String xposedModule(File apk, File out, String requestedClass) throws Exception {
        String manifest = PremiumToolkit.manifestText(apk);
        String targetPackage = first(manifest, "package=\"([^\"]+)\"");
        if (targetPackage.isEmpty()) throw new IOException("AndroidManifest.xml could not be read");

        TreeSet<String> classes;
        if (requestedClass != null && !requestedClass.trim().isEmpty()) {
            String value = requestedClass.trim();
            if (value.startsWith("L") && value.endsWith(";")) {
                value = value.substring(1, value.length() - 1);
            }
            classes = new TreeSet<>();
            classes.add(value.replace('/', '.'));
        } else {
            classes = candidateClasses(apk, targetPackage);
        }
        String modulePackage = targetPackage + ".juzoorhook";
        File project = new File(out, "xposed-" + System.currentTimeMillis());
        File src = new File(project, "src/" + modulePackage.replace('.', '/'));
        File assets = new File(project, "assets");
        src.mkdirs();
        assets.mkdirs();

        String className = "JuzoorHook";
        ZipUtil.writeFile(new File(assets, "xposed_init"), modulePackage + "." + className + "\n");
        ZipUtil.writeFile(new File(project, "AndroidManifest.xml"), xposedManifest());
        ZipUtil.writeFile(new File(src, className + ".java"),
                xposedJava(modulePackage, targetPackage, classes));
        ZipUtil.writeFile(new File(project, "build.gradle"), xposedGradle(modulePackage));
        ZipUtil.writeFile(new File(project, "settings.gradle"), xposedSettings());
        ZipUtil.writeFile(new File(project, "gradle.properties"),
                "android.useAndroidX=true\norg.gradle.jvmargs=-Xmx2048m\n");
        ZipUtil.writeFile(new File(project, "README.md"), xposedReadme(targetPackage, classes));

        File zip = new File(out, "xposed-" + targetPackage + ".zip");
        ZipUtil.zipDirectory(project, zip);
        StringBuilder sb = new StringBuilder();
        sb.append("XPOSED MODULE GENERATOR\n=======================\n\n");
        sb.append("Target package: ").append(targetPackage).append('\n');
        sb.append("Target class:   ").append(classes.isEmpty() ? "(auto-discovered)"
                : classes.first()).append('\n');
        sb.append("Module package: ").append(modulePackage).append('\n');
        sb.append("Hook classes:   ").append(classes.size()).append('\n');
        for (String cls : classes) sb.append("  ").append(cls).append('\n');
        sb.append("\nProject: ").append(project.getAbsolutePath()).append('\n');
        sb.append("ZIP:     ").append(zip.getAbsolutePath()).append("\n\n");
        sb.append("Build it with Gradle, install the APK, then enable the module in\n");
        sb.append("LSPosed/Xposed and reboot. The module hooks all constructors of the\n");
        sb.append("listed classes and logs every hit through XposedBridge.log.\n");
        LogManager.s("PremiumV520: Xposed module for " + targetPackage + " -> " + zip.getName());
        return sb.toString();
    }

    private static String xposedManifest() {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                + "    android:versionCode=\"1\"\n"
                + "    android:versionName=\"1.0\">\n"
                + "    <uses-sdk android:minSdkVersion=\"26\" android:targetSdkVersion=\"34\" />\n"
                + "    <application android:label=\"Juzoor Xposed\" android:allowBackup=\"false\" />\n"
                + "    <meta-data android:name=\"xposedmodule\" android:value=\"true\" />\n"
                + "    <meta-data android:name=\"xposeddescription\"\n"
                + "        android:value=\"Generated offline by Juzoor - hooks target classes\" />\n"
                + "    <meta-data android:name=\"xposedminversion\" android:value=\"82\" />\n"
                + "</manifest>\n";
    }

    private static String xposedJava(String modulePackage, String targetPackage, Set<String> classes) {
        StringBuilder java = new StringBuilder();
        java.append("package ").append(modulePackage).append(";\n\n");
        java.append("import de.robv.android.xposed.IXposedHookLoadPackage;\n");
        java.append("import de.robv.android.xposed.XC_MethodHook;\n");
        java.append("import de.robv.android.xposed.XposedBridge;\n");
        java.append("import de.robv.android.xposed.XposedHelpers;\n");
        java.append("import de.robv.android.xposed.callbacks.XC_LoadPackage;\n\n");
        java.append("/** Generated offline by Juzoor 5.2.0. */\n");
        java.append("public final class JuzoorHook implements IXposedHookLoadPackage {\n");
        java.append("    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {\n");
        java.append("        if (!\"").append(javaLiteral(targetPackage))
                .append("\".equals(lp.packageName)) return;\n");
        java.append("        XposedBridge.log(\"[Juzoor] loaded in \" + lp.packageName);\n");
        int i = 0;
        for (String cls : classes) {
            String field = "target" + (i++);
            java.append("        try {\n");
            java.append("            Class<?> ").append(field)
                    .append(" = XposedHelpers.findClass(\"").append(javaLiteral(cls))
                    .append("\", lp.classLoader);\n");
            java.append("            XposedBridge.hookAllConstructors(").append(field)
                    .append(", new XC_MethodHook() {\n");
            java.append("                @Override protected void afterHookedMethod(MethodHookParam p) {\n");
            java.append("                    XposedBridge.log(\"[Juzoor] ").append(cls)
                    .append(" constructed\");\n");
            java.append("                }\n");
            java.append("            });\n");
            java.append("        } catch (Throwable t) {\n");
            java.append("            XposedBridge.log(\"[Juzoor] hook failed: \" + t);\n");
            java.append("        }\n");
        }
        java.append("    }\n}\n");
        return java.toString();
    }

    private static String xposedGradle(String modulePackage) {
        return "plugins { id 'com.android.application' version '8.7.3' }\n\n"
                + "android {\n"
                + "    namespace '" + modulePackage + "'\n"
                + "    compileSdk 35\n"
                + "    defaultConfig {\n"
                + "        applicationId '" + modulePackage + "'\n"
                + "        minSdk 26\n"
                + "        targetSdk 34\n"
                + "        versionCode 1\n"
                + "        versionName '1.0'\n"
                + "    }\n"
                + "    sourceSets {\n"
                + "        main {\n"
                + "            manifest.srcFile 'AndroidManifest.xml'\n"
                + "            java.srcDirs = ['src']\n"
                + "            assets.srcDirs = ['assets']\n"
                + "        }\n"
                + "    }\n"
                + "    compileOptions {\n"
                + "        sourceCompatibility JavaVersion.VERSION_17\n"
                + "        targetCompatibility JavaVersion.VERSION_17\n"
                + "    }\n"
                + "}\n\n"
                + "dependencies {\n"
                + "    compileOnly 'de.robv.android.xposed:api:82'\n"
                + "}\n";
    }

    private static String xposedSettings() {
        return "pluginManagement {\n"
                + "    repositories { google(); mavenCentral(); gradlePluginPortal() }\n"
                + "}\n"
                + "dependencyResolutionManagement {\n"
                + "    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)\n"
                + "    repositories {\n"
                + "        google()\n"
                + "        mavenCentral()\n"
                + "        maven { url 'https://api.xposed.info/' }\n"
                + "    }\n"
                + "}\n"
                + "rootProject.name = 'JuzoorXposed'\n";
    }

    private static String xposedReadme(String pkg, Set<String> classes) {
        StringBuilder sb = new StringBuilder("# Juzoor Xposed module\n\n");
        sb.append("Target: `").append(pkg).append("`\n\n");
        sb.append("Hooked classes:\n");
        for (String cls : classes) sb.append("- `").append(cls).append("`\n");
        sb.append("\nBuild with `gradle assembleRelease`, install on a rooted device\n");
        sb.append("with LSPosed/Xposed, enable the module, then reboot.\n");
        return sb.toString();
    }

    private static TreeSet<String> candidateClasses(File apk, String pkg) throws IOException {
        TreeSet<String> out = new TreeSet<>();
        String prefix = "L" + pkg.replace('.', '/');
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().matches("classes[0-9]*\\.dex")) continue;
                if (entry.getSize() > 128L * 1024 * 1024) continue;
                byte[] dex = readStream(zip.getInputStream(entry));
                for (String value : DexStrings.readStrings(dex)) {
                    if (value.startsWith(prefix) && value.endsWith(";") && value.indexOf('/') > 0) {
                        out.add(value.substring(1, value.length() - 1).replace('/', '.'));
                    }
                }
            }
        } finally {
            zip.close();
        }
        if (out.size() > 12) {
            TreeSet<String> limited = new TreeSet<>();
            for (String cls : out) {
                if (limited.size() >= 12) break;
                limited.add(cls);
            }
            return limited;
        }
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* 4. Native library patcher                                          */
    /* ------------------------------------------------------------------ */

    static String patchNative(Context ctx, File apk, String entry, long offset,
                              String hex, File out) throws Exception {
        if (entry == null || !entry.startsWith("lib/") || !entry.endsWith(".so")) {
            throw new IOException("Choose a lib/<abi>/*.so path");
        }
        byte[] patch = parseHex(hex);
        if (patch.length == 0) throw new IOException("Enter at least one hex byte");

        ZipFile zip = new ZipFile(apk);
        byte[] library;
        try {
            ZipEntry target = zip.getEntry(entry);
            if (target == null) throw new IOException("Library not found: " + entry);
            if (target.getSize() > 128L * 1024 * 1024) throw new IOException("Library too large");
            library = readStream(zip.getInputStream(target));
        } finally {
            zip.close();
        }
        if (offset < 0 || offset + patch.length > library.length) {
            throw new IOException("Patch is outside the library (size " + library.length + ")");
        }
        byte[] original = new byte[patch.length];
        System.arraycopy(library, (int) offset, original, 0, patch.length);
        System.arraycopy(patch, 0, library, (int) offset, patch.length);

        Repackager.Options options = options(ctx);
        options.replacements.put(entry, library);
        File output = new File(out, "native-patched-" + System.currentTimeMillis() + ".apk");
        Repackager.Result result = Repackager.run(apk, output, options, null);
        if (!result.success) throw new IOException(result.error);

        StringBuilder sb = new StringBuilder();
        sb.append("NATIVE LIBRARY PATCHER\n======================\n\n");
        sb.append("Library:  ").append(entry).append('\n');
        sb.append("Offset:   0x").append(Long.toHexString(offset)).append('\n');
        sb.append("Before:   ").append(hex(original)).append('\n');
        sb.append("After:    ").append(hex(patch)).append('\n');
        sb.append("Output:   ").append(output.getAbsolutePath()).append('\n');
        sb.append("Signing:  ").append(result.signature).append("\n\n");
        sb.append("The patched library is stored back in the same ABI folder, the\n");
        sb.append("archive is rebuilt and signed with the bundled local key.\n");
        LogManager.s("PremiumV520: patched " + entry + " @0x" + Long.toHexString(offset));
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 5. Resource packer                                                 */
    /* ------------------------------------------------------------------ */

    static String packResources(Context ctx, File apk, File replacements,
                                File out) throws Exception {
        if (replacements == null || !replacements.isFile()) {
            throw new IOException("Replacement ZIP not found");
        }
        Repackager.Options options = options(ctx);
        int accepted = 0;
        int skipped = 0;
        ZipFile zip = new ZipFile(replacements);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/');
                while (name.startsWith("/")) name = name.substring(1);
                if (name.contains("..") || entry.getSize() > 256L * 1024 * 1024) {
                    skipped++;
                    continue;
                }
                boolean allowed = name.startsWith("res/")
                        || name.equals("resources.arsc")
                        || name.equals("AndroidManifest.xml");
                if (!allowed) { skipped++; continue; }
                byte[] data = readStream(zip.getInputStream(entry));
                if (name.equals("resources.arsc")) validateArsc(data);
                options.replacements.put(name, data);
                accepted++;
            }
        } finally {
            zip.close();
        }
        if (accepted == 0) throw new IOException("The replacement ZIP contains no res/ or resources.arsc entries");

        File output = new File(out, "resource-packed-" + System.currentTimeMillis() + ".apk");
        Repackager.Result result = Repackager.run(apk, output, options, null);
        if (!result.success) throw new IOException(result.error);

        StringBuilder sb = new StringBuilder();
        sb.append("RESOURCE PACKER\n===============\n\n");
        sb.append("Input:      ").append(apk.getName()).append('\n');
        sb.append("Replacement ZIP: ").append(replacements.getName()).append('\n');
        sb.append("Packed:     ").append(accepted).append(" entry(ies)\n");
        sb.append("Skipped:    ").append(skipped).append(" unsafe/unsupported entry(ies)\n");
        sb.append("Output:     ").append(output.getAbsolutePath()).append('\n');
        sb.append("Signing:    ").append(result.signature).append("\n\n");
        sb.append("resources.arsc is copied as a validated binary table (type 0x0002).\n");
        sb.append("XML resources stay compiled AXML; edit them with Juzoor's manifest or\n");
        sb.append("resource tools before packing, or rebuild with aapt2 on a PC.\n");
        LogManager.s("PremiumV520: packed " + accepted + " resource entries into "
                + output.getName());
        return sb.toString();
    }

    private static void validateArsc(byte[] data) throws IOException {
        if (data.length < 12 || (data[0] & 0xFF) != 0x02 || (data[1] & 0xFF) != 0x00) {
            throw new IOException("resources.arsc is not a valid binary resource table");
        }
    }

    /* ------------------------------------------------------------------ */
    /* shared helpers                                                     */
    /* ------------------------------------------------------------------ */

    private static Repackager.Options options(Context ctx) {
        Repackager.Options options = new Repackager.Options();
        options.v1 = Prefs.signV1();
        options.v2 = Prefs.signV2();
        options.v3 = Prefs.signV3();
        options.minSdk = 26;
        options.keystore = KeystoreUtil.defaultKeystore(ctx);
        options.storePass = KeystoreUtil.PASSWORD;
        options.keyPass = KeystoreUtil.PASSWORD;
        options.alias = KeystoreUtil.ALIAS;
        return options;
    }

    private static byte[] parseHex(String value) throws IOException {
        if (value == null) return new byte[0];
        String clean = value.replaceAll("(?i)0x", "").replaceAll("[^0-9a-fA-F]", "");
        if (clean.length() % 2 != 0) throw new IOException("Hex needs an even number of digits");
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format(Locale.US, "%02X", b & 0xFF));
        return sb.toString();
    }

    private static String javaLiteral(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String first(String text, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(text == null ? "" : text);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static byte[] readStream(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static byte[] readFile(File file) throws IOException {
        if (file.length() > 256L * 1024 * 1024) {
            throw new IOException("Payload is larger than 256 MB");
        }
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.max(1024, file.length()));
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
