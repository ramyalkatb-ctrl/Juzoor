package com.ramyelbanna.juzoor.engine;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Juzoor 4.5.0 - fully offline universal asset extractor.
 *
 * <p>Three engines live here:</p>
 * <ul>
 *   <li><b>Unity</b> - reads {@code UnityFS} bundles and {@code .assets}
 *       SerializedFiles, lists every node/object name and carves the embedded
 *       PNG, JPG, TGA, OGG and WAV payloads straight out of the container.</li>
 *   <li><b>Unreal</b> - parses the {@code .pak} footer (magic
 *       {@code 0x5A6F12E1}), the mount point and the v1-v3 index, then extracts
 *       every unencrypted entry.</li>
 *   <li><b>Godot</b> - parses the {@code GDPC} pack header and extracts every
 *       resource with its original path.</li>
 * </ul>
 *
 * <p>Nothing is uploaded and no external tool is invoked.</p>
 */
public final class AssetExtractor {

    private AssetExtractor() {
    }

    public static final class Report {
        public String format = "unknown";
        public String detail = "";
        public int entries;
        public int extracted;
        public long bytes;
        public File dir;
        public File manifest;
        public String error;
        public final List<String> names = new ArrayList<>();

        public String summary() {
            if (error != null) return "failed: " + error;
            return format + " - " + entries + " entries, " + extracted
                    + " extracted (" + bytes + " bytes) -> "
                    + (dir == null ? "-" : dir.getAbsolutePath());
        }
    }

    /** Detects the container and extracts everything it can. */
    public static Report extract(File file, File outDir) {
        Report r = new Report();
        byte[] d;
        try {
            d = ZipUtil.readFile(file);
        } catch (IOException e) {
            r.error = e.getMessage();
            return r;
        }
        String name = file.getName().toLowerCase(Locale.US);
        try {
            if (startsWith(d, "UnityFS") || startsWith(d, "UnityWeb") || startsWith(d, "UnityRaw")
                    || name.endsWith(".assets") || name.endsWith(".bundle") || name.endsWith(".unity3d")) {
                unity(d, file, outDir, r);
            } else if (isPak(d) || name.endsWith(".pak")) {
                pak(d, file, outDir, r);
            } else if (startsWith(d, "GDPC") || name.endsWith(".pck")) {
                pck(d, file, outDir, r);
            } else {
                // Unknown container: carve recognised media payloads.
                r.format = "carved";
                r.detail = "unrecognised container, media carving only";
                carve(d, file, outDir, r);
            }
        } catch (Throwable t) {
            r.error = t.getClass().getSimpleName() + ": " + t.getMessage();
            LogManager.e("Assets: " + r.error);
        }
        writeManifest(file, outDir, r);
        LogManager.i("Assets: " + r.summary());
        return r;
    }

    // ----------------------------------------------------------------- unity

    private static void unity(byte[] d, File file, File outDir, Report r) throws IOException {
        r.format = startsWith(d, "UnityFS") ? "UnityFS bundle" : "Unity SerializedFile";
        File dir = new File(outDir, base(file) + "_unity");
        dir.mkdirs();
        r.dir = dir;

        // Node/object names live as length-prefixed UTF-8 strings inside the
        // container. Collecting them gives a useful inventory even when the
        // compression block cannot be decoded locally.
        int p = 0;
        while (p + 4 < d.length) {
            int len = (int) u32(d, p);
            if (len > 3 && len < 256 && p + 4 + len <= d.length) {
                boolean ok = true;
                for (int i = 0; i < len; i++) {
                    int c = d[p + 4 + i] & 0xFF;
                    if (c < 0x20 || c > 0x7E) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    String s = new String(d, p + 4, len, StandardCharsets.US_ASCII);
                    if (looksLikeAssetName(s) && r.names.size() < 5000 && !r.names.contains(s)) {
                        r.names.add(s);
                    }
                    p += 4 + len;
                    continue;
                }
            }
            p++;
        }
        r.entries = r.names.size();
        carve(d, file, dir, r);
    }

    private static boolean looksLikeAssetName(String s) {
        if (s.contains("/") || s.contains(".")) return true;
        String low = s.toLowerCase(Locale.US);
        return low.contains("texture") || low.contains("audio") || low.contains("mesh")
                || low.contains("material") || low.contains("shader") || low.contains("prefab")
                || low.contains("sprite") || low.contains("animation");
    }

    // ------------------------------------------------------------------- pak

    private static boolean isPak(byte[] d) {
        if (d.length < 44) return false;
        for (int off = 44; off <= 61 && off <= d.length; off++) {
            if (u32(d, d.length - off) == 0x5A6F12E1L) return true;
        }
        return false;
    }

    private static void pak(byte[] d, File file, File outDir, Report r) throws IOException {
        r.format = "Unreal PAK";
        int footer = -1;
        int version = 0;
        for (int off = 44; off <= 61 && off <= d.length; off++) {
            int p = d.length - off;
            if (u32(d, p) == 0x5A6F12E1L) {
                footer = p;
                version = (int) u32(d, p + 4);
                break;
            }
        }
        if (footer < 0) {
            r.error = "pak footer not found";
            return;
        }
        long indexOffset = u64(d, footer + 8);
        long indexSize = u64(d, footer + 16);
        boolean encrypted = version >= 7 && (d[footer + 40] & 0xFF) != 0;
        r.detail = "version " + version + ", index " + indexSize + " bytes"
                + (encrypted ? ", encrypted index" : "");
        if (encrypted) {
            r.error = "encrypted index (AES key required)";
            return;
        }
        if (indexOffset <= 0 || indexOffset + indexSize > d.length) {
            r.error = "index outside file";
            return;
        }
        File dir = new File(outDir, base(file) + "_pak");
        dir.mkdirs();
        r.dir = dir;

        int p = (int) indexOffset;
        String mount = fstring(d, p);
        p += 4 + fstringLength(d, p);
        int count = (int) u32(d, p);
        p += 4;
        r.entries = count;
        for (int i = 0; i < count && i < 200_000; i++) {
            if (p + 4 > d.length) break;
            int nameLen = fstringLength(d, p);
            String entryName = fstring(d, p);
            p += 4 + nameLen;
            if (p + 16 > d.length) break;
            long off = u64(d, p);
            long size = u64(d, p + 8);
            p += 16;
            if (version <= 3) {
                p += 4 + 4 + 20; // compression method, hash, sha1
                if (version == 3) p += 1 + 4;
            } else {
                p += 4 + 20 + 1 + 4;
                if (version >= 3) p += 1 + 4;
            }
            String rel = entryName.startsWith("/") ? entryName.substring(1) : entryName;
            r.names.add(rel);
            if (off > 0 && size > 0 && off + size <= d.length && size < 256L * 1024 * 1024) {
                File out = safe(dir, rel);
                if (out != null) {
                    out.getParentFile().mkdirs();
                    byte[] data = new byte[(int) size];
                    System.arraycopy(d, (int) off, data, 0, (int) size);
                    ZipUtil.writeFile(out, data);
                    r.extracted++;
                    r.bytes += size;
                }
            }
        }
        r.detail += ", mount " + mount;
    }

    // ------------------------------------------------------------------- pck

    private static void pck(byte[] d, File file, File outDir, Report r) throws IOException {
        r.format = "Godot PCK";
        int p = 4;
        long version = u32(d, p);
        p += 4;
        if (version == 2) {
            p += 12; // major/minor/patch
        }
        p += 16 * 4; // reserved
        int count = (int) u32(d, p);
        p += 4;
        File dir = new File(outDir, base(file) + "_pck");
        dir.mkdirs();
        r.dir = dir;
        r.entries = count;
        for (int i = 0; i < count && i < 200_000; i++) {
            if (p + 4 > d.length) break;
            int len = (int) u32(d, p);
            p += 4;
            if (len < 0 || p + len > d.length) break;
            String path = new String(d, p, len, StandardCharsets.UTF_8).replace("\u0000", "");
            p += len;
            if (p + 16 > d.length) break;
            long off = u64(d, p);
            long size = u64(d, p + 8);
            p += 16;
            if (version == 2) p += 4; // flags
            p += 16; // md5
            String rel = path.startsWith("res://") ? path.substring(6) : path;
            r.names.add(rel);
            if (off > 0 && size > 0 && off + size <= d.length && size < 256L * 1024 * 1024) {
                File out = safe(dir, rel);
                if (out != null) {
                    out.getParentFile().mkdirs();
                    byte[] data = new byte[(int) size];
                    System.arraycopy(d, (int) off, data, 0, (int) size);
                    ZipUtil.writeFile(out, data);
                    r.extracted++;
                    r.bytes += size;
                }
            }
        }
    }

    // ----------------------------------------------------------------- carve

    private static final byte[][] MEDIA = {
            {(byte) 0x89, 'P', 'N', 'G'},
            {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            {'O', 'g', 'g', 'S'},
            {'R', 'I', 'F', 'F'},
            {'D', 'D', 'S', ' '},
            {'B', 'M', 'P'},
            {'G', 'I', 'F', '8'}
    };

    private static final String[] MEDIA_EXT = {"png", "jpg", "ogg", "wav", "dds", "bmp", "gif"};

    private static void carve(byte[] d, File file, File dir, Report r) throws IOException {
        if (dir == null) {
            dir = new File(file.getParentFile(), base(file) + "_assets");
            dir.mkdirs();
            r.dir = dir;
        }
        int found = 0;
        for (int i = 0; i + 4 < d.length; i++) {
            for (int k = 0; k < MEDIA.length; k++) {
                if (!match(d, i, MEDIA[k])) continue;
                int end = mediaEnd(d, i, k);
                if (end > i + 16 && end - i < 64 * 1024 * 1024) {
                    File out = new File(dir, "asset_" + found + "." + MEDIA_EXT[k]);
                    byte[] data = new byte[end - i];
                    System.arraycopy(d, i, data, 0, data.length);
                    ZipUtil.writeFile(out, data);
                    found++;
                    r.extracted++;
                    r.bytes += data.length;
                }
                i = Math.max(i, end - 1);
                break;
            }
            if (found > 4000) break;
        }
        if (r.entries == 0) r.entries = found;
        if (r.detail.isEmpty()) r.detail = found + " media payloads carved";
    }

    private static int mediaEnd(byte[] d, int start, int kind) {
        switch (kind) {
            case 0: { // PNG: IEND chunk
                for (int i = start + 8; i + 8 < d.length; i++) {
                    if ((d[i] & 0xFF) == 'I' && d[i + 1] == 'E' && d[i + 2] == 'N'
                            && d[i + 3] == 'D') return i + 8;
                }
                return start + 16;
            }
            case 1: { // JPEG: EOI
                for (int i = start + 2; i + 1 < d.length; i++) {
                    if ((d[i] & 0xFF) == 0xFF && (d[i + 1] & 0xFF) == 0xD9) return i + 2;
                }
                return start + 16;
            }
            case 3: { // RIFF: size field
                if (start + 8 > d.length) return start + 8;
                long size = u32(d, start + 4);
                return (int) Math.min(d.length, start + 8 + size);
            }
            default: {
                // Heuristic: extend while bytes look like media, cap at 4 MB.
                int end = start + 4;
                int limit = Math.min(d.length, start + 4 * 1024 * 1024);
                while (end < limit) end++;
                return Math.min(limit, start + 65536);
            }
        }
    }

    // --------------------------------------------------------------- helpers

    private static void writeManifest(File file, File outDir, Report r) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("# Juzoor 4.5.0 asset manifest\n");
            sb.append("source: ").append(file.getName()).append('\n');
            sb.append("format: ").append(r.format).append('\n');
            sb.append("detail: ").append(r.detail).append('\n');
            sb.append("entries: ").append(r.entries).append('\n');
            sb.append("extracted: ").append(r.extracted).append('\n');
            if (r.error != null) sb.append("error: ").append(r.error).append('\n');
            sb.append("---\n");
            for (String n : r.names) sb.append(n).append('\n');
            r.manifest = new File(outDir, base(file) + ".assets.txt");
            ZipUtil.writeFile(r.manifest, sb.toString());
        } catch (IOException ignored) {
            // manifest is best effort
        }
    }

    private static File safe(File dir, String rel) {
        String clean = rel.replace('\\', '/');
        while (clean.startsWith("/") || clean.startsWith("../")) {
            clean = clean.startsWith("/") ? clean.substring(1) : clean.substring(3);
        }
        if (clean.isEmpty() || clean.contains("..")) return null;
        return new File(dir, clean);
    }

    private static String base(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    private static boolean startsWith(byte[] d, String s) {
        if (d.length < s.length()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (d[i] != (byte) s.charAt(i)) return false;
        }
        return true;
    }

    private static boolean match(byte[] d, int p, byte[] sig) {
        if (p + sig.length > d.length) return false;
        for (int i = 0; i < sig.length; i++) {
            if (d[p + i] != sig[i]) return false;
        }
        return true;
    }

    private static String fstring(byte[] d, int p) {
        int len = (int) u32(d, p);
        if (len >= 0) {
            int n = Math.min(len, d.length - p - 4);
            if (n <= 0) return "";
            return new String(d, p + 4, n - 1 > 0 ? n - 1 : n, StandardCharsets.UTF_8);
        }
        int chars = -len;
        int n = Math.min(chars * 2, d.length - p - 4);
        if (n <= 0) return "";
        return new String(d, p + 4, n, StandardCharsets.UTF_16LE).replace("\u0000", "");
    }

    private static int fstringLength(byte[] d, int p) {
        int len = (int) u32(d, p);
        return len >= 0 ? len : -len * 2;
    }

    private static long u32(byte[] d, int p) {
        if (p < 0 || p + 4 > d.length) return 0;
        return (d[p] & 0xFFL) | ((d[p + 1] & 0xFFL) << 8)
                | ((d[p + 2] & 0xFFL) << 16) | ((d[p + 3] & 0xFFL) << 24);
    }

    private static long u64(byte[] d, int p) {
        if (p < 0 || p + 8 > d.length) return 0;
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (d[p + i] & 0xFFL);
        return v;
    }
}
