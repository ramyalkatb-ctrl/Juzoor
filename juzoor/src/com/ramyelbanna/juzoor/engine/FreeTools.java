package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Juzoor 4.5.0 - the six tools available to Trial users.
 *
 * <p>Every routine is local and read-only.  The hex viewer is hard capped at
 * 1 MB so a Trial device can never be used to dump a whole binary; the hash
 * calculator, APK inspector, log search, image viewer and theme switcher have
 * no artificial limits.</p>
 */
public final class FreeTools {

    /** Trial hex viewer hard cap: 1 MB. */
    public static final int HEX_LIMIT = 1024 * 1024;

    private FreeTools() {
    }

    // ------------------------------------------------------------ hex viewer

    public static String hex(File file) {
        StringBuilder sb = new StringBuilder(1 << 14);
        byte[] data = StringExtractor.read(file, HEX_LIMIT);
        sb.append("HEX ").append(file.getName()).append("  ")
                .append(data.length).append(" / ").append(file.length()).append(" bytes");
        if (file.length() > HEX_LIMIT) {
            sb.append("  (Trial limit 1 MB)");
        }
        sb.append("\n\n");
        for (int off = 0; off < data.length; off += 16) {
            sb.append(String.format(Locale.US, "%08x  ", off));
            for (int i = 0; i < 16; i++) {
                if (off + i < data.length) {
                    sb.append(String.format(Locale.US, "%02x ", data[off + i] & 0xFF));
                } else {
                    sb.append("   ");
                }
                if (i == 7) sb.append(' ');
            }
            sb.append(" |");
            for (int i = 0; i < 16 && off + i < data.length; i++) {
                int c = data[off + i] & 0xFF;
                sb.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
            }
            sb.append("|\n");
        }
        LogManager.i("FreeTools: hex view " + file.getName() + " (" + data.length + " bytes)");
        return sb.toString();
    }

    // ---------------------------------------------------------------- hashes

    public static String hashes(File file) {
        StringBuilder sb = new StringBuilder();
        sb.append("HASH ").append(file.getName()).append("  ").append(file.length()).append(" bytes\n\n");
        String[] algos = {"MD5", "SHA-1", "SHA-256"};
        for (String algo : algos) {
            sb.append(algo).append(": ").append(digest(algo, file)).append('\n');
        }
        LogManager.i("FreeTools: hashes " + file.getName());
        return sb.toString();
    }

    private static String digest(String algo, File file) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance(algo);
            byte[] data = ZipUtil.readFile(file);
            byte[] out = md.digest(data);
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return "error: " + e.getMessage();
        }
    }

    // ------------------------------------------------------------ apk info

    public static String apkInfo(Context ctx, File apk) {
        StringBuilder sb = new StringBuilder();
        PackageManager pm = ctx.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES
                        | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
        if (info == null) {
            sb.append("APK INFO\n\nnot a readable APK: ").append(apk.getName());
            return sb.toString();
        }
        ApplicationInfo ai = info.applicationInfo;
        sb.append("APK INFO\n\n");
        sb.append("file:        ").append(apk.getName()).append('\n');
        sb.append("size:        ").append(apk.length()).append(" bytes\n");
        sb.append("package:     ").append(info.packageName).append('\n');
        sb.append("version:     ").append(info.versionName).append(" (").append(info.versionCode).append(")\n");
        if (ai != null) {
            ai.sourceDir = apk.getAbsolutePath();
            ai.publicSourceDir = apk.getAbsolutePath();
            sb.append("label:       ").append(ai.loadLabel(pm)).append('\n');
            sb.append("minSdk:      ").append(ai.minSdkVersion).append('\n');
            sb.append("targetSdk:   ").append(ai.targetSdkVersion).append('\n');
            sb.append("debuggable:  ").append((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0).append('\n');
            sb.append("arch:        ").append(architectures(apk)).append('\n');
        }
        sb.append("activities:  ").append(info.activities == null ? 0 : info.activities.length).append('\n');
        sb.append("services:    ").append(info.services == null ? 0 : info.services.length).append('\n');
        sb.append("receivers:   ").append(info.receivers == null ? 0 : info.receivers.length).append('\n');
        sb.append("\npermissions (").append(info.requestedPermissions == null ? 0
                : info.requestedPermissions.length).append("):\n");
        if (info.requestedPermissions != null) {
            for (String p : info.requestedPermissions) sb.append("  ").append(p).append('\n');
        }
        if (ai != null) {
            try {
                Drawable icon = ai.loadIcon(pm);
                if (icon != null) {
                    File dir = new File(ctx.getFilesDir(), "free");
                    dir.mkdirs();
                    File out = new File(dir, "icon-" + info.packageName + ".png");
                    Bitmap bmp = drawableBitmap(icon);
                    if (bmp != null) {
                        FileOutputStream fos = new FileOutputStream(out);
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                        fos.close();
                        sb.append("\nicon saved: ").append(out.getAbsolutePath()).append('\n');
                    }
                }
            } catch (Throwable ignored) {
                // icon extraction is best effort
            }
        }
        LogManager.i("FreeTools: apk info " + info.packageName);
        return sb.toString();
    }

    /** ABI folders present in the archive, or a pure-Java note. */
    public static String architectures(File apk) {
        TreeSet<String> abis = new TreeSet<>();
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (!name.startsWith("lib/")) continue;
                    int slash = name.indexOf('/', 4);
                    if (slash > 4) abis.add(name.substring(4, slash));
                }
            } finally {
                zip.close();
            }
        } catch (Throwable ignored) {
        }
        if (abis.isEmpty()) return "none (pure Java/Kotlin)";
        StringBuilder sb = new StringBuilder();
        for (String abi : abis) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(abi);
        }
        return sb.toString();
    }

    private static byte[] zipEntry(File apk, String name, int limit) throws IOException {
        ZipFile zip = new ZipFile(apk);
        try {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) return null;
            return readStream(zip.getInputStream(entry), limit);
        } finally {
            zip.close();
        }
    }

    private static byte[] readStream(InputStream in, int limit) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                int keep = Math.min(n, Math.max(0, limit - total));
                if (keep > 0) out.write(buf, 0, keep);
                total += keep;
                if (total >= limit) break;
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static Bitmap drawableBitmap(Drawable d) {
        int w = Math.max(1, d.getIntrinsicWidth());
        int h = Math.max(1, d.getIntrinsicHeight());
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return bmp;
    }

    // ------------------------------------------------------------ log search

    public static String searchLogs(String query) {
        StringBuilder sb = new StringBuilder();
        List<LogManager.Entry> all = LogManager.all();
        int hits = 0;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        for (LogManager.Entry e : all) {
            String line = "[" + e.level + "] " + e.message;
            if (q.isEmpty() || line.toLowerCase(Locale.US).contains(q)) {
                sb.append(line).append('\n');
                hits++;
                if (hits >= 500) break;
            }
        }
        LogManager.i("FreeTools: log search '" + query + "' -> " + hits + " hits");
        return hits == 0 ? "No log entries matched: " + query : sb.toString();
    }

    // ----------------------------------------------------------- image viewer

    public static String imageInfo(File file) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), o);
        StringBuilder sb = new StringBuilder();
        sb.append("IMAGE ").append(file.getName()).append('\n');
        sb.append("size:   ").append(file.length()).append(" bytes\n");
        sb.append("width:  ").append(o.outWidth).append('\n');
        sb.append("height: ").append(o.outHeight).append('\n');
        sb.append("format: ").append(o.outMimeType == null ? "unknown" : o.outMimeType).append('\n');
        LogManager.i("FreeTools: image " + file.getName() + " " + o.outWidth + "x" + o.outHeight);
        return sb.toString();
    }

    // --------------------------------------------------------- MD5 only

    public static String md5(File file) {
        StringBuilder sb = new StringBuilder();
        sb.append("MD5 ").append(file.getName()).append("  ").append(file.length()).append(" bytes\n\n");
        sb.append(digest("MD5", file)).append('\n');
        LogManager.i("FreeTools: MD5 " + file.getName());
        return sb.toString();
    }

    // ---------------------------------------------------- signature verifier

    /** Basic v1/v2/v3 check; no certificate pinning and no deep analysis. */
    public static String signature(File apk) {
        StringBuilder sb = new StringBuilder();
        sb.append("SIGNATURE ").append(apk.getName()).append('\n');
        sb.append("size:    ").append(apk.length()).append(" bytes\n");
        sb.append("sha-256: ").append(digest("SHA-256", apk)).append("\n\n");
        ApkSigning.SignResult result = new ApkSigning.SignResult();
        ApkSigning.verify(apk, result, null);
        sb.append("v1 (JAR): ").append(result.verifiedV1).append('\n');
        sb.append("v2 (APK): ").append(result.verifiedV2).append('\n');
        sb.append("v3 (APK): ").append(result.verifiedV3).append('\n');
        sb.append("schemes:  ").append(result.describe()).append('\n');
        sb.append("verdict:  ").append(result.schemeCount > 0
                ? "signature block is valid" : "no valid signature found").append('\n');
        LogManager.i("FreeTools: signature check " + apk.getName()
                + " [" + result.describe() + "]");
        return sb.toString();
    }

    // ------------------------------------------------- manifest text viewer

    /** Dumps AndroidManifest.xml as raw bytes/strings without decoding AXML. */
    public static String manifestRaw(File apk) {
        StringBuilder sb = new StringBuilder();
        sb.append("ANDROIDMANIFEST.XML (raw, AXML not decoded)\n");
        sb.append("file: ").append(apk.getName()).append("\n\n");
        byte[] data;
        try {
            data = zipEntry(apk, "AndroidManifest.xml", 2 * 1024 * 1024);
        } catch (IOException e) {
            data = null;
        }
        if (data == null) {
            sb.append("No AndroidManifest.xml entry in this archive.\n");
            return sb.toString();
        }
        sb.append("bytes: ").append(data.length).append("\n\n");
        int limit = Math.min(data.length, 8192);
        for (int i = 0; i < limit; i += 32) {
            int end = Math.min(limit, i + 32);
            StringBuilder text = new StringBuilder();
            for (int j = i; j < end; j++) {
                int c = data[j] & 0xFF;
                text.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
            }
            sb.append(text).append('\n');
        }
        if (data.length > limit) sb.append("... (preview limited to 8 KB)\n");
        sb.append("\nUTF-16 pool strings:\n");
        TreeSet<String> strings = utf16Strings(data);
        int shown = 0;
        for (String value : strings) {
            if (shown++ >= 120) {
                sb.append("... (").append(strings.size() - 120).append(" more)\n");
                break;
            }
            sb.append("  ").append(value).append('\n');
        }
        LogManager.i("FreeTools: raw manifest " + apk.getName()
                + " (" + data.length + " bytes)");
        return sb.toString();
    }

    private static TreeSet<String> utf16Strings(byte[] data) {
        TreeSet<String> out = new TreeSet<>();
        StringBuilder run = new StringBuilder();
        for (int i = 0; i + 1 < data.length; i += 2) {
            int c = ((data[i + 1] & 0xFF) << 8) | (data[i] & 0xFF);
            if (c >= 0x20 && c < 0x7F) {
                run.append((char) c);
            } else {
                if (run.length() >= 2) out.add(run.toString());
                run.setLength(0);
            }
        }
        if (run.length() >= 2) out.add(run.toString());
        return out;
    }

    // ------------------------------------------------------- exact search

    /**
     * Exact byte/UTF-8/UTF-16 search over every archive entry (or a plain
     * file).  No regex, no fuzzy matching and no decoded text.
     */
    public static String exactSearch(File file, String query) {
        String needle = query == null ? "" : query.trim();
        StringBuilder sb = new StringBuilder();
        sb.append("EXACT SEARCH\nfile:  ").append(file.getName()).append('\n');
        sb.append("query: ").append(needle).append("\n\n");
        if (needle.isEmpty()) {
            sb.append("Type an exact word or phrase first.\n");
            return sb.toString();
        }
        byte[] utf8 = needle.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] utf16 = needle.getBytes(java.nio.charset.StandardCharsets.UTF_16LE);
        int hits = 0;
        try {
            ZipFile zip = new ZipFile(file);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements() && hits < 500) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory() || entry.getSize() > 64L * 1024 * 1024) continue;
                    byte[] data = readStream(zip.getInputStream(entry), 64 * 1024 * 1024);
                    hits += appendHits(sb, entry.getName(), data, utf8, utf16, hits);
                }
            } finally {
                zip.close();
            }
        } catch (IOException notZip) {
            try {
                byte[] data = ZipUtil.readFile(file);
                hits += appendHits(sb, file.getName(), data, utf8, utf16, 0);
            } catch (Throwable t) {
                sb.append("Could not read file: ").append(t).append('\n');
                return sb.toString();
            }
        } catch (Throwable t) {
            sb.append("Search failed: ").append(t).append('\n');
            return sb.toString();
        }
        if (hits == 0) sb.append("No exact match.\n");
        else sb.append("\n").append(hits).append(" match(es).\n");
        LogManager.i("FreeTools: exact search '" + needle + "' -> " + hits + " hits");
        return sb.toString();
    }

    private static int appendHits(StringBuilder sb, String name, byte[] data,
                                  byte[] utf8, byte[] utf16, int already) {
        int count = 0;
        int remaining = Math.max(0, 500 - already);
        int[] offsets = find(data, utf8, remaining);
        for (int offset : offsets) {
            sb.append(name).append("  @0x").append(Integer.toHexString(offset)).append("  UTF-8\n");
            count++;
        }
        remaining -= offsets.length;
        if (remaining > 0 && utf16.length > 0) {
            offsets = find(data, utf16, remaining);
            for (int offset : offsets) {
                sb.append(name).append("  @0x").append(Integer.toHexString(offset)).append("  UTF-16\n");
                count++;
            }
        }
        return count;
    }

    private static int[] find(byte[] data, byte[] needle, int limit) {
        if (needle.length == 0 || limit <= 0) return new int[0];
        List<Integer> hits = new ArrayList<>();
        int end = data.length - needle.length;
        outer:
        for (int i = 0; i <= end; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (data[i + j] != needle[j]) continue outer;
            }
            hits.add(i);
            if (hits.size() >= limit) break;
        }
        int[] out = new int[hits.size()];
        for (int i = 0; i < out.length; i++) out[i] = hits.get(i);
        return out;
    }

    // ------------------------------------------------------ icon extractor

    public static final class Icon {
        public File file;
        public String packageName = "";
        public int width;
        public int height;
    }

    /** Saves the highest-resolution launcher icon bundled in the APK. */
    public static Icon icon(Context ctx, File apk) throws Exception {
        PackageManager pm = ctx.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_ACTIVITIES);
        if (info == null || info.applicationInfo == null) {
            throw new IOException("not a readable APK");
        }
        ApplicationInfo ai = info.applicationInfo;
        ai.sourceDir = apk.getAbsolutePath();
        ai.publicSourceDir = apk.getAbsolutePath();
        Drawable drawable = ai.loadIcon(pm);
        Bitmap bitmap = drawableBitmap(drawable);
        if (bitmap == null) throw new IOException("no launcher icon");
        File dir = new File(ctx.getFilesDir(), "free");
        if (!dir.exists()) dir.mkdirs();
        File out = new File(dir, "icon-" + info.packageName + ".png");
        FileOutputStream fos = new FileOutputStream(out);
        try {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } finally {
            fos.close();
        }
        Icon result = new Icon();
        result.file = out;
        result.packageName = info.packageName;
        result.width = bitmap.getWidth();
        result.height = bitmap.getHeight();
        LogManager.i("FreeTools: icon " + info.packageName + " " + result.width + "x" + result.height);
        return result;
    }

    // ------------------------------------------------------ DEX string search

    /** Result of an exact search over the DEX string tables only. */
    public static final class DexSearch {
        public int entries;
        public int hits;
        public String report = "";
    }

    /**
     * 5.1.0 - searches only the string tables of {@code classes*.dex}.  The
     * query is a literal substring, never a regular expression, and the raw
     * archive bytes are not scanned (that is the Premium exact search).
     */
    public static DexSearch dexStrings(File apk, String query) {
        DexSearch out = new DexSearch();
        String needle = query == null ? "" : query.trim();
        StringBuilder sb = new StringBuilder();
        sb.append("DEX STRING SEARCH\nfile:  ").append(apk.getName()).append('\n');
        sb.append("query: ").append(needle).append("\n\n");
        if (needle.isEmpty()) {
            sb.append("Type a DEX string first.\n");
            out.report = sb.toString();
            return out;
        }
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements() && out.hits < 1000) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory() || !entry.getName().matches("classes[0-9]*\\.dex")) continue;
                    if (entry.getSize() > 128L * 1024 * 1024) continue;
                    byte[] data = readStream(zip.getInputStream(entry), 128 * 1024 * 1024);
                    List<String> strings = DexStrings.readStrings(data);
                    out.entries += strings.size();
                    for (String value : strings) {
                        if (!value.contains(needle)) continue;
                        out.hits++;
                        sb.append(entry.getName()).append("  ").append(value).append('\n');
                        if (out.hits >= 1000) break;
                    }
                }
            } finally {
                zip.close();
            }
        } catch (Throwable t) {
            sb.append("Could not read DEX strings: ").append(t).append('\n');
        }
        if (out.hits == 0) sb.append("No DEX string matched.\n");
        else sb.append('\n').append(out.hits).append(" match(es) in ")
                .append(out.entries).append(" DEX string entries.\n");
        out.report = sb.toString();
        LogManager.i("FreeTools: DEX string search '" + needle + "' -> "
                + out.hits + " / " + out.entries);
        return out;
    }

    // ---------------------------------------------------- raw asset extraction

    public static final class AssetExtract {
        public int files;
        public long bytes;
        public File directory;
        public String error = "";
    }

    /**
     * 5.1.0 - copies every entry below {@code assets/} byte-for-byte.  Paths
     * are canonicalised before writing so a crafted {@code ../} entry cannot
     * escape the destination directory.
     */
    public static AssetExtract extractAssets(Context ctx, File apk) {
        File base = ctx.getExternalFilesDir(null);
        if (base == null) base = ctx.getFilesDir();
        return extractAssets(apk, new File(base, "free/assets-" + System.currentTimeMillis()));
    }

    /** Pure extraction entry point used by the unit test and the Activity. */
    static AssetExtract extractAssets(File apk, File dir) {
        AssetExtract result = new AssetExtract();
        result.directory = dir;
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                String root = dir.getCanonicalPath() + File.separator;
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (!name.startsWith("assets/") || name.equals("assets/")) continue;
                    File target = new File(dir, name.substring("assets/".length()));
                    String path = target.getCanonicalPath();
                    if (!path.startsWith(root)) continue;
                    if (entry.isDirectory()) {
                        target.mkdirs();
                        continue;
                    }
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    InputStream in = zip.getInputStream(entry);
                    FileOutputStream fos = new FileOutputStream(target);
                    byte[] buf = new byte[65536];
                    int n;
                    try {
                        while ((n = in.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            result.bytes += n;
                        }
                    } finally {
                        fos.close();
                        in.close();
                    }
                    result.files++;
                }
            } finally {
                zip.close();
            }
        } catch (Throwable t) {
            result.error = String.valueOf(t);
            LogManager.e("FreeTools: raw asset extraction failed: " + t);
        }
        LogManager.i("FreeTools: raw assets " + result.files + " file(s), "
                + result.bytes + " byte(s) -> " + dir.getAbsolutePath());
        return result;
    }

    // ------------------------------------------------------ permissions viewer

    public static final class Permission {
        public String name = "";
        public String label = "";
        public String protection = "normal";
        public boolean dangerous;
    }

    public static final class Permissions {
        public final List<Permission> entries = new ArrayList<>();
        public int declaredInManifest;
        public int dangerous;
        public String report = "";
    }

    /**
     * 5.2.0 - permissions viewer.  The archive is read through the platform
     * package parser, so the list reflects the compiled manifest (including
     * permissions merged from libraries) without running any app code.
     */
    public static Permissions permissions(Context ctx, File apk) {
        Permissions out = new Permissions();
        PackageManager pm = ctx.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_PERMISSIONS);
        StringBuilder sb = new StringBuilder();
        sb.append("PERMISSIONS\nfile: ").append(apk.getName()).append("\n\n");
        if (info == null) {
            sb.append("This file is not a readable APK archive.\n");
            out.report = sb.toString();
            return out;
        }
        String[] requested = info.requestedPermissions == null ? new String[0]
                : info.requestedPermissions;
        out.declaredInManifest = requested.length;
        sb.append("package: ").append(info.packageName).append('\n');
        sb.append("declared: ").append(requested.length).append("\n\n");
        for (String name : requested) {
            Permission permission = new Permission();
            permission.name = name == null ? "" : name;
            permission.label = permission.name;
            try {
                android.content.pm.PermissionInfo pi = pm.getPermissionInfo(permission.name, 0);
                permission.label = String.valueOf(pi.loadLabel(pm));
                permission.dangerous = (pi.protectionLevel
                        & android.content.pm.PermissionInfo.PROTECTION_DANGEROUS) != 0;
                permission.protection = protectionName(pi.protectionLevel);
            } catch (Throwable ignored) {
                permission.protection = "unknown";
            }
            if (permission.dangerous) out.dangerous++;
            out.entries.add(permission);
            sb.append(permission.dangerous ? "[DANGEROUS] " : "[normal]    ")
                    .append(permission.name);
            if (!permission.label.equals(permission.name)) {
                sb.append("  (").append(permission.label).append(')');
            }
            sb.append('\n');
        }
        if (requested.length == 0) sb.append("No permissions requested.\n");
        out.report = sb.toString();
        LogManager.i("FreeTools: permissions " + info.packageName + " -> "
                + requested.length + " declared, " + out.dangerous + " dangerous");
        return out;
    }

    private static String protectionName(int level) {
        int base = level & 0x0f;
        if ((level & android.content.pm.PermissionInfo.PROTECTION_DANGEROUS) != 0) return "dangerous";
        if ((level & android.content.pm.PermissionInfo.PROTECTION_SIGNATURE) != 0) return "signature";
        if (base == android.content.pm.PermissionInfo.PROTECTION_NORMAL) return "normal";
        return "special";
    }

    // --------------------------------------------------- native library viewer

    public static final class NativeLib {
        public String path = "";
        public String abi = "";
        public long bytes;
        public int bits;
        public String machine = "unknown";
        public boolean elf;
    }

    /** 5.2.0 - lists every lib/<abi>/*.so with its ELF machine and bitness. */
    public static List<NativeLib> nativeLibraries(File apk) {
        List<NativeLib> out = new ArrayList<>();
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory() || !name.startsWith("lib/")
                            || !name.endsWith(".so")) continue;
                    String[] parts = name.split("/");
                    NativeLib lib = new NativeLib();
                    lib.path = name;
                    lib.abi = parts.length > 1 ? parts[1] : "?";
                    lib.bytes = entry.getSize() >= 0 ? entry.getSize() : 0;
                    byte[] head = readStream(zip.getInputStream(entry), 20);
                    lib.elf = head.length >= 20 && (head[0] & 0xFF) == 0x7F
                            && head[1] == 'E' && head[2] == 'L' && head[3] == 'F';
                    if (lib.elf) {
                        lib.bits = head[4] == 2 ? 64 : 32;
                        int lo = head[18] & 0xFF;
                        int hi = head[19] & 0xFF;
                        int machine = head[5] == 2 ? (lo << 8) | hi : lo | (hi << 8);
                        lib.machine = elfMachine(machine);
                    }
                    out.add(lib);
                }
            } finally {
                zip.close();
            }
        } catch (Throwable t) {
            LogManager.w("FreeTools: native library scan failed: " + t);
        }
        LogManager.i("FreeTools: native libraries " + out.size() + " in " + apk.getName());
        return out;
    }

    private static String elfMachine(int machine) {
        switch (machine) {
            case 0x03: return "x86";
            case 0x08: return "MIPS";
            case 0x28: return "ARM";
            case 0x2A: return "SuperH";
            case 0x3E: return "x86-64";
            case 0xB7: return "AArch64";
            case 0xF3: return "RISC-V";
            default: return "0x" + Integer.toHexString(machine);
        }
    }

    // --------------------------------------------------- APK size breakdown

    public static final class SizeBreakdown {
        public long dex;
        public long resources;
        public long assets;
        public long nativeLibs;
        public long meta;
        public long other;
        public long total;
        public int entries;
        public String report = "";

        public long[] values() {
            return new long[]{dex, resources, assets, nativeLibs, meta, other};
        }
    }

    /**
     * 5.2.0 - uncompressed size per archive category.  The values are the
     * real payload sizes, not the compressed APK bytes, so the pie chart
     * explains what the app will unpack to and why a dex/resource-heavy build
     * takes more memory.
     */
    public static SizeBreakdown sizeBreakdown(File apk) {
        SizeBreakdown out = new SizeBreakdown();
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    long size = entry.getSize();
                    if (size < 0) size = Math.max(0, entry.getCompressedSize());
                    if (name.matches("classes[0-9]*\\.dex")) out.dex += size;
                    else if (name.equals("resources.arsc") || name.startsWith("res/")) out.resources += size;
                    else if (name.startsWith("assets/")) out.assets += size;
                    else if (name.startsWith("lib/")) out.nativeLibs += size;
                    else if (name.startsWith("META-INF/") || name.equals("AndroidManifest.xml")) out.meta += size;
                    else out.other += size;
                    out.total += size;
                    out.entries++;
                }
            } finally {
                zip.close();
            }
        } catch (Throwable t) {
            LogManager.w("FreeTools: size breakdown failed: " + t);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("APK SIZE BREAKDOWN\nfile:  ").append(apk.getName()).append('\n');
        sb.append("apk:   ").append(apk.length()).append(" bytes compressed\n");
        sb.append("total: ").append(out.total).append(" bytes uncompressed\n\n");
        appendSize(sb, "DEX", out.dex, out.total);
        appendSize(sb, "Resources", out.resources, out.total);
        appendSize(sb, "Assets", out.assets, out.total);
        appendSize(sb, "Native libs", out.nativeLibs, out.total);
        appendSize(sb, "META-INF", out.meta, out.total);
        appendSize(sb, "Other", out.other, out.total);
        out.report = sb.toString();
        LogManager.i("FreeTools: size breakdown " + out.entries + " entries, "
                + out.total + " bytes");
        return out;
    }

    private static void appendSize(StringBuilder sb, String label, long value, long total) {
        int percent = total <= 0 ? 0 : (int) Math.round(value * 100.0 / total);
        sb.append(String.format(Locale.US, "%-12s %10d bytes  %3d%%", label, value, percent))
                .append('\n');
    }

    // ---------------------------------------------------------- theme switch

    public static String toggleTheme(Context ctx) {
        boolean dark = Prefs.dark();
        Prefs.setDark(!dark);
        String mode = !dark ? "dark" : "light";
        LogManager.i("FreeTools: theme switched to " + mode);
        return "Theme: " + mode;
    }
}
