package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.os.Environment;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Juzoor 5.7.0 - the modding safety net.
 *
 * <p>Every patch engine goes through this class before it touches an APK:
 * the original is copied to {@code Juzoor_Backups/}, the rewritten DEX is
 * parsed again (the dry run), and the result can be restored with one tap.
 * Patch recipes are exported as small readable {@code .jpatch} text files,
 * so a user can keep or share the exact tool, target and diff that produced
 * a modded APK. Everything is local; no file leaves the device.</p>
 */
public final class PatchSafety {

    public static final String BACKUP_DIR = "Juzoor_Backups";
    public static final String PATCH_EXTENSION = ".jpatch";
    public static final int PATCH_VERSION = 1;

    /** One APK copied before it was patched. */
    public static final class Backup {
        public final File file;
        public final String originalName;
        public final String packageName;
        public final String tool;
        public final long createdAt;
        public final long bytes;

        Backup(File file, String originalName, String packageName, String tool,
               long createdAt, long bytes) {
            this.file = file;
            this.originalName = originalName;
            this.packageName = packageName;
            this.tool = tool;
            this.createdAt = createdAt;
            this.bytes = bytes;
        }

        public String label() {
            return originalName + " · " + tool;
        }
    }

    /** Exported/imported patch recipe. */
    public static final class Patch {
        public String tool = "bool";
        public String target = "";
        public String arg = "";
        public String template = "god";
        public long createdAt;
        public String diff = "";
    }

    private PatchSafety() {
    }

    /* ------------------------------------------------------------------ */
    /* Backups                                                            */
    /* ------------------------------------------------------------------ */

    /**
     * The public backup folder when it is writable, otherwise the app's
     * external files directory. Android 11+ may deny the root of shared
     * storage until MANAGE_EXTERNAL_STORAGE is granted; patching must still
     * have a safety copy, so the fallback is always available.
     */
    public static File backupDir(Context ctx) {
        File shared = new File(Environment.getExternalStorageDirectory(), BACKUP_DIR);
        try {
            if (shared.isDirectory() || shared.mkdirs()) return shared;
        } catch (Throwable ignored) {
            // Fall through to the app-specific directory.
        }
        File base = ctx == null ? null : ctx.getExternalFilesDir(null);
        if (base == null && ctx != null) base = ctx.getFilesDir();
        File fallback = base == null ? new File(System.getProperty("java.io.tmpdir", "."),
                BACKUP_DIR) : new File(base, BACKUP_DIR);
        fallback.mkdirs();
        return fallback;
    }

    /** Copies {@code apk} into {@code dir} and writes its metadata sidecar. */
    public static Backup createBackup(File apk, File dir, String tool) throws IOException {
        if (apk == null || !apk.isFile()) throw new IOException("APK not found");
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new IOException("Cannot create the backup folder");
        }
        String original = apk.getName();
        String base = safeName(original.replaceAll("(?i)\\.apk$", ""));
        long now = System.currentTimeMillis();
        File target = new File(dir, base + "-" + now + ".apk");
        int suffix = 1;
        while (target.exists()) {
            target = new File(dir, base + "-" + now + "-" + suffix++ + ".apk");
        }
        copy(apk, target);
        String pkg = packageName(apk);
        File meta = metaFile(target);
        try {
            writeText(meta, "version=1\n"
                    + "original=" + escape(original) + "\n"
                    + "package=" + escape(pkg) + "\n"
                    + "tool=" + escape(tool == null ? "" : tool) + "\n"
                    + "created=" + now + "\n"
                    + "bytes=" + target.length() + "\n");
        } catch (IOException exception) {
            target.delete();
            throw exception;
        }
        return new Backup(target, original, pkg, tool == null ? "" : tool, now, target.length());
    }

    /** Backups newest first. Files without a sidecar are still listed. */
    public static List<Backup> list(File dir) {
        List<Backup> out = new ArrayList<>();
        File[] files = dir == null ? null : dir.listFiles();
        if (files == null) return out;
        for (File file : files) {
            if (!file.isFile() || !file.getName().toLowerCase(Locale.US).endsWith(".apk")) continue;
            String original = file.getName();
            String pkg = "";
            String tool = "";
            long created = file.lastModified();
            File meta = metaFile(file);
            if (meta.isFile()) {
                try {
                    for (String line : readText(meta).split("\n")) {
                        int eq = line.indexOf('=');
                        if (eq <= 0) continue;
                        String key = line.substring(0, eq);
                        String value = unescape(line.substring(eq + 1));
                        if ("original".equals(key) && !value.isEmpty()) original = value;
                        else if ("package".equals(key)) pkg = value;
                        else if ("tool".equals(key)) tool = value;
                        else if ("created".equals(key)) created = Long.parseLong(value);
                    }
                } catch (Throwable ignored) {
                    // A damaged sidecar must not hide a usable backup.
                }
            }
            out.add(new Backup(file, original, pkg, tool, created, file.length()));
        }
        Collections.sort(out, new Comparator<Backup>() {
            @Override
            public int compare(Backup a, Backup b) {
                return Long.compare(b.createdAt, a.createdAt);
            }
        });
        return out;
    }

    /** Copies a backup back to {@code outDir} under its original file name. */
    public static File restore(Backup backup, File outDir) throws IOException {
        if (backup == null || !backup.file.isFile()) throw new IOException("Backup not found");
        if (outDir == null || (!outDir.isDirectory() && !outDir.mkdirs())) {
            throw new IOException("Cannot create the restore folder");
        }
        File target = new File(outDir, safeOriginalName(backup.originalName));
        copy(backup.file, target);
        return target;
    }

    public static void delete(Backup backup) {
        if (backup == null) return;
        backup.file.delete();
        metaFile(backup.file).delete();
    }

    private static File metaFile(File apk) {
        return new File(apk.getParentFile(), apk.getName() + ".meta");
    }

    /* ------------------------------------------------------------------ */
    /* Dry run                                                             */
    /* ------------------------------------------------------------------ */

    /**
     * Parses every DEX in the archive with dexlib2 before the APK is signed.
     * A malformed rewrite is caught here instead of crashing the host app.
     */
    public static String dryRun(File apk) throws IOException {
        if (apk == null || !apk.isFile()) throw new IOException("APK not found");
        int dexFiles = 0;
        int classes = 0;
        ZipFile zip = new ZipFile(apk);
        File tempDir = new File(apk.getParentFile(), "dry-" + System.nanoTime());
        tempDir.mkdirs();
        try {
            java.util.Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry entry = en.nextElement();
                if (!entry.getName().matches("classes[0-9]*\\.dex")) continue;
                File temp = new File(tempDir, entry.getName());
                copy(zip.getInputStream(entry), temp);
                try {
                    DexBackedDexFile dex = DexFileFactory.loadDexFile(temp, null);
                    classes += dex.getClasses().size();
                } catch (Throwable t) {
                    throw new IOException("Invalid DEX " + entry.getName() + ": " + t, t);
                }
                dexFiles++;
            }
        } finally {
            zip.close();
            ZipUtil.deleteRecursive(tempDir);
        }
        if (dexFiles == 0) throw new IOException("No DEX file found");
        return "Dry run passed: " + dexFiles + " DEX file(s), " + classes + " class(es)";
    }

    /** Verifies one freshly written DEX byte array for the in-memory patch path. */
    public static int verifyDex(byte[] data, File work) throws IOException {
        if (data == null || data.length < 112) throw new IOException("Empty DEX output");
        File temp = new File(work, "verify-" + System.nanoTime() + ".dex");
        try {
            writeBytes(temp, data);
            try {
                DexBackedDexFile dex = DexFileFactory.loadDexFile(temp, null);
                return dex.getClasses().size();
            } catch (Throwable t) {
                throw new IOException("Invalid DEX: " + t, t);
            }
        } finally {
            temp.delete();
        }
    }

    /* ------------------------------------------------------------------ */
    /* Patch recipes                                                       */
    /* ------------------------------------------------------------------ */

    public static File exportPatch(File dir, Patch patch) throws IOException {
        if (patch == null) throw new IOException("Patch is empty");
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new IOException("Cannot create the patch folder");
        }
        File file = new File(dir, "juzoor-" + safeName(patch.tool) + "-"
                + System.currentTimeMillis() + PATCH_EXTENSION);
        writeText(file, "version=" + PATCH_VERSION + "\n"
                + "tool=" + escape(patch.tool) + "\n"
                + "target=" + escape(patch.target) + "\n"
                + "arg=" + escape(patch.arg) + "\n"
                + "template=" + escape(patch.template) + "\n"
                + "created=" + (patch.createdAt <= 0 ? System.currentTimeMillis() : patch.createdAt)
                + "\n" + "diff=" + escape(patch.diff) + "\n");
        return file;
    }

    public static Patch readPatch(File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("Patch file not found");
        Patch patch = new Patch();
        boolean versionSeen = false;
        for (String line : readText(file).split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq);
            String value = unescape(line.substring(eq + 1));
            if ("version".equals(key)) {
                versionSeen = true;
                if (!String.valueOf(PATCH_VERSION).equals(value)) {
                    throw new IOException("Unsupported patch version: " + value);
                }
            } else if ("tool".equals(key)) patch.tool = value;
            else if ("target".equals(key)) patch.target = value;
            else if ("arg".equals(key)) patch.arg = value;
            else if ("template".equals(key)) patch.template = value;
            else if ("created".equals(key)) {
                try {
                    patch.createdAt = Long.parseLong(value);
                } catch (NumberFormatException ignored) {
                }
            } else if ("diff".equals(key)) patch.diff = value;
        }
        if (!versionSeen) throw new IOException("Missing patch version (not a Juzoor patch file)");
        if (patch.tool.isEmpty()) throw new IOException("Patch has no tool");
        return patch;
    }

    public static String sha256(File file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            InputStream in = new FileInputStream(file);
            try {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) > 0) md.update(buffer, 0, n);
            } finally {
                in.close();
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Small utilities                                                    */
    /* ------------------------------------------------------------------ */

    public static String safeName(String value) {
        if (value == null || value.trim().isEmpty()) return "backup";
        return value.trim().replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /** Keeps the user-visible file name but strips any directory component. */
    static String safeOriginalName(String value) {
        if (value == null || value.trim().isEmpty()) return "restored.apk";
        String name = new File(value.trim().replace('\\', '/')).getName();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) return "restored.apk";
        return name;
    }

    private static String packageName(File apk) {
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                ZipEntry entry = zip.getEntry("AndroidManifest.xml");
                if (entry == null) return "";
                byte[] data = readAll(zip.getInputStream(entry));
                String text = BinaryXml.decode(data);
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("package=\"([^\"]+)\"").matcher(text);
                return m.find() ? m.group(1) : "";
            } finally {
                zip.close();
            }
        } catch (Throwable ignored) {
            return "";
        }
    }

    static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "");
    }

    static String unescape(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                sb.append(next == 'n' ? '\n' : next);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static void copy(File from, File to) throws IOException {
        File parent = to.getParentFile();
        if (parent != null) parent.mkdirs();
        FileInputStream in = new FileInputStream(from);
        try {
            copy(in, to);
        } finally {
            in.close();
        }
    }

    static void copy(InputStream in, File to) throws IOException {
        File parent = to.getParentFile();
        if (parent != null) parent.mkdirs();
        FileOutputStream out = new FileOutputStream(to);
        try {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        } finally {
            out.close();
            in.close();
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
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

    static String readText(File file) throws IOException {
        return new String(readAll(new FileInputStream(file)), java.nio.charset.StandardCharsets.UTF_8);
    }

    static void writeText(File file, String text) throws IOException {
        writeBytes(file, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static void writeBytes(File file, byte[] data) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        FileOutputStream out = new FileOutputStream(file);
        try {
            out.write(data);
        } finally {
            out.close();
        }
    }
}
