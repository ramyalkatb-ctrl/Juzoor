package com.ramyelbanna.juzoor.engine;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Juzoor 5.0.0 - byte-level search, dump and patch for binary files.
 *
 * <p>The Activity never loads a whole .so or .dex into memory: dumps read a
 * bounded window and searches stream 64 KB chunks with an overlap so a pattern
 * crossing a chunk boundary is still found.  Patching writes to the same file
 * only after creating a one-time {@code .bak} copy.</p>
 */
public final class HexEdit {

    public static final int DEFAULT_DUMP = 512;
    private static final int CHUNK = 64 * 1024;

    private HexEdit() {
    }

    public static byte[] parseHex(String text) throws IllegalArgumentException {
        if (text == null) throw new IllegalArgumentException("empty hex pattern");
        String clean = text.replace("0x", "").replace("0X", "")
                .replace(" ", "").replace(":", "").replace("-", "").replace("\n", "")
                .trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("empty hex pattern");
        if ((clean.length() & 1) != 0) throw new IllegalArgumentException("hex needs an even number of digits");
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(clean.charAt(i * 2), 16);
            int lo = Character.digit(clean.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) throw new IllegalArgumentException("not hexadecimal: " + text);
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    public static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }

    /** Hex + ASCII window starting at {@code offset}. */
    public static String dump(File file, long offset, int length) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("file not found");
        if (offset < 0) offset = 0;
        if (length <= 0) length = DEFAULT_DUMP;
        length = Math.min(length, 16 * 1024);
        long available = Math.max(0, file.length() - offset);
        int read = (int) Math.min(length, available);
        byte[] data = new byte[read];
        RandomAccessFile raf = new RandomAccessFile(file, "r");
        try {
            raf.seek(offset);
            raf.readFully(data, 0, read);
        } finally {
            raf.close();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("HEX ").append(file.getName()).append("  offset=0x")
                .append(Long.toHexString(offset)).append("  length=").append(read)
                .append(" / ").append(file.length()).append(" bytes\n\n");
        long base = offset;
        for (int i = 0; i < data.length; i += 16) {
            sb.append(String.format(Locale.US, "%08x  ", base + i));
            for (int j = 0; j < 16; j++) {
                if (i + j < data.length) sb.append(String.format(Locale.US, "%02x ", data[i + j] & 0xFF));
                else sb.append("   ");
                if (j == 7) sb.append(' ');
            }
            sb.append(" |");
            for (int j = 0; j < 16 && i + j < data.length; j++) {
                int c = data[i + j] & 0xFF;
                sb.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
            }
            sb.append("|\n");
        }
        return sb.toString();
    }

    /** Streams the file and returns up to {@code limit} matching offsets. */
    public static long[] find(File file, byte[] pattern, int limit) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("file not found");
        if (pattern == null || pattern.length == 0) return new long[0];
        if (limit <= 0) limit = 200;
        List<Long> hits = new ArrayList<>();
        RandomAccessFile raf = new RandomAccessFile(file, "r");
        try {
            long position = 0;
            long fileLength = raf.length();
            byte[] chunk = new byte[CHUNK + pattern.length];
            int carry = 0;
            while (position < fileLength && hits.size() < limit) {
                raf.seek(position);
                int n = raf.read(chunk, carry, CHUNK);
                if (n <= 0) break;
                int total = carry + n;
                long base = position - carry;
                for (int i = 0; i <= total - pattern.length && hits.size() < limit; i++) {
                    boolean match = true;
                    for (int j = 0; j < pattern.length; j++) {
                        if (chunk[i + j] != pattern[j]) {
                            match = false;
                            break;
                        }
                    }
                    if (match) hits.add(base + i);
                }
                carry = Math.min(pattern.length - 1, total);
                if (carry > 0) System.arraycopy(chunk, total - carry, chunk, 0, carry);
                position += n;
                if (position >= fileLength) break;
            }
        } finally {
            raf.close();
        }
        long[] out = new long[hits.size()];
        for (int i = 0; i < out.length; i++) out[i] = hits.get(i);
        return out;
    }

    /**
     * Replaces bytes at {@code offset}.  The first patch creates
     * {@code <name>.bak}; later patches reuse it so the original bytes are
     * always one rename away.
     */
    public static void patch(File file, long offset, byte[] replacement) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("file not found");
        if (replacement == null || replacement.length == 0) throw new IOException("empty replacement");
        if (offset < 0 || offset + replacement.length > file.length()) {
            throw new IOException("patch is outside the file");
        }
        File backup = new File(file.getParentFile(), file.getName() + ".bak");
        if (!backup.exists()) {
            copy(file, backup);
        }
        RandomAccessFile raf = new RandomAccessFile(file, "rw");
        try {
            raf.seek(offset);
            raf.write(replacement);
        } finally {
            raf.close();
        }
    }

    private static void copy(File from, File to) throws IOException {
        RandomAccessFile in = new RandomAccessFile(from, "r");
        FileOutputStream out = new FileOutputStream(to);
        try {
            byte[] buf = new byte[CHUNK];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
            out.close();
        }
    }
}
