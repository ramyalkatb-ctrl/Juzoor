package com.ramyelbanna.juzoor.engine;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Streaming byte-by-byte string extractor for native libraries.
 *
 * <p>A 50 MB {@code .so} is read in 256 KB windows through a
 * {@link BufferedInputStream}; strings are written straight to disk, so the
 * extractor never holds the whole file (or the whole string table) in memory.
 * Four layers are recovered:</p>
 *
 * <ul>
 *   <li>printable ASCII runs (every run, no minimum length),</li>
 *   <li>UTF-8 runs including Arabic, CJK and emoji,</li>
 *   <li>UTF-16 LE/BE runs (the encoding used by many packers),</li>
 *   <li>Base64 and hex payloads that decode to readable text.</li>
 * </ul>
 */
public final class NativeStrings {

    private static final int CHUNK = 256 * 1024;
    private static final int MIN = 0;   // 4.6.0: no minimum length
    private static final int MAX_RUN = 16 * 1024;

    public static final class Result {
        public int ascii;
        public int utf8;
        public int utf16;
        public int encoded;
        public int total;
        public File file;
        public long bytesRead;
    }

    private NativeStrings() {
    }

    /**
     * Scans {@code in} and writes every recovered string to {@code out}.
     * When {@code append} is false the file is truncated first.
     */
    public static Result scan(File in, File out, boolean append) throws IOException {
        return scan(in, out, append, "native");
    }

    /** Same scanner, with a caller-supplied label used in the file header. */
    public static Result scan(File in, File out, boolean append, String kind) throws IOException {
        Result r = new Result();
        r.file = out;
        File parent = out.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        Writer writer = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(out, append), StandardCharsets.UTF_8), 65536);
        try {
            if (!append) {
                writer.write("# Juzoor " + kind + " strings — " + in.getName() + "\n");
                writer.write("# ASCII · UTF-8 · UTF-16 LE/BE · decoded Base64/Hex\n\n");
            } else {
                writer.write("\n# Appended: " + in.getName() + "\n\n");
            }
            InputStream raw = new BufferedInputStream(new FileInputStream(in), CHUNK);
            try {
                AsciiState ascii = new AsciiState(writer, r);
                Utf8State utf8 = new Utf8State(writer, r);
                Utf16State le0 = new Utf16State(writer, r, true, 0);
                Utf16State le1 = new Utf16State(writer, r, true, 1);
                Utf16State be0 = new Utf16State(writer, r, false, 0);
                Utf16State be1 = new Utf16State(writer, r, false, 1);
                byte[] chunk = new byte[CHUNK];
                int read;
                while ((read = raw.read(chunk)) > 0) {
                    r.bytesRead += read;
                    ascii.accept(chunk, read);
                    utf8.accept(chunk, read);
                    le0.accept(chunk, read);
                    le1.accept(chunk, read);
                    be0.accept(chunk, read);
                    be1.accept(chunk, read);
                }
                ascii.finish();
                utf8.finish();
                le0.finish();
                le1.finish();
                be0.finish();
                be1.finish();
            } finally {
                raw.close();
            }
        } finally {
            writer.close();
        }
        r.total = r.ascii + r.utf8 + r.utf16 + r.encoded;
        return r;
    }

    /* --------------------------------------------------------------- states */

    /** ASCII runs, continued across windows instead of split or repeated. */
    private static final class AsciiState {
        private final Writer w;
        private final Result r;
        private final StringBuilder sb = new StringBuilder();

        AsciiState(Writer w, Result r) {
            this.w = w;
            this.r = r;
        }

        void accept(byte[] d, int len) throws IOException {
            for (int i = 0; i < len; i++) {
                int c = d[i] & 0xFF;
                boolean ok = c >= 0x20 && c < 0x7F;
                if (ok) {
                    if (sb.length() < MAX_RUN) sb.append((char) c);
                } else if (sb.length() > MIN) {
                    emitRun(sb, w, r, 0);
                }
            }
        }

        void finish() throws IOException {
            if (sb.length() > MIN) emitRun(sb, w, r, 0);
        }
    }

    /** UTF-8 runs (non-ASCII only), with partial sequences carried across windows. */
    private static final class Utf8State {
        private final Writer w;
        private final Result r;
        private final StringBuilder sb = new StringBuilder();
        private final byte[] pending = new byte[4];
        private int pendingLen;
        private boolean nonAscii;

        Utf8State(Writer w, Result r) {
            this.w = w;
            this.r = r;
        }

        void accept(byte[] chunk, int len) throws IOException {
            byte[] d = chunk;
            int n = len;
            if (pendingLen > 0) {
                byte[] work = new byte[pendingLen + len];
                System.arraycopy(pending, 0, work, 0, pendingLen);
                System.arraycopy(chunk, 0, work, pendingLen, len);
                d = work;
                n = work.length;
                pendingLen = 0;
            }
            int i = 0;
            while (i < n) {
                int b = d[i] & 0xFF;
                if (b < 0x80) {
                    if (printableAscii(b)) {
                        if (sb.length() < MAX_RUN) sb.append((char) b);
                    } else {
                        flushUtf8();
                    }
                    i++;
                    continue;
                }
                int need = (b & 0xE0) == 0xC0 ? 1 : (b & 0xF0) == 0xE0 ? 2
                        : (b & 0xF8) == 0xF0 ? 3 : -1;
                if (need < 0) {
                    flushUtf8();
                    i++;
                    continue;
                }
                if (i + need >= n) {
                    int remain = Math.min(n - i, pending.length);
                    System.arraycopy(d, i, pending, 0, remain);
                    pendingLen = remain;
                    break;
                }
                int cp = b & (need == 1 ? 0x1F : need == 2 ? 0x0F : 0x07);
                boolean valid = true;
                for (int k = 1; k <= need; k++) {
                    int cb = d[i + k] & 0xFF;
                    if ((cb & 0xC0) != 0x80) { valid = false; break; }
                    cp = (cp << 6) | (cb & 0x3F);
                }
                if (!valid || cp < 0x80 || cp > 0x10FFFF || (cp >= 0xD800 && cp <= 0xDFFF)) {
                    flushUtf8();
                    i++;
                    continue;
                }
                if (readable(cp)) {
                    if (sb.length() < MAX_RUN) sb.appendCodePoint(cp);
                    if (cp > 0x7F) nonAscii = true;
                } else {
                    flushUtf8();
                }
                i += need + 1;
            }
        }

        void finish() throws IOException {
            flushUtf8();
            pendingLen = 0;
        }

        private void flushUtf8() throws IOException {
            if (nonAscii && sb.length() > MIN) emitRun(sb, w, r, 1);
            sb.setLength(0);
            nonAscii = false;
        }
    }

    /** One UTF-16 alignment with one carried byte for odd-length windows. */
    private static final class Utf16State {
        private final Writer w;
        private final Result r;
        private final boolean little;
        private final int phase;
        private final StringBuilder sb = new StringBuilder();
        private int pending = -1;

        Utf16State(Writer w, Result r, boolean little, int phase) {
            this.w = w;
            this.r = r;
            this.little = little;
            this.phase = phase;
        }

        void accept(byte[] chunk, int len) throws IOException {
            byte[] d = chunk;
            int n = len;
            int start = phase;
            if (pending >= 0) {
                byte[] work = new byte[len + 1];
                work[0] = (byte) pending;
                System.arraycopy(chunk, 0, work, 1, len);
                d = work;
                n = work.length;
                start = 0;
                pending = -1;
            }
            int i = start;
            for (; i + 1 < n; i += 2) {
                int a = d[i] & 0xFF;
                int b = d[i + 1] & 0xFF;
                if (little) {
                    if (b == 0 && printableAscii(a)) {
                        if (sb.length() < MAX_RUN) sb.append((char) a);
                    } else if (sb.length() > MIN) {
                        emitRun(sb, w, r, 2);
                    }
                } else {
                    if (a == 0 && printableAscii(b)) {
                        if (sb.length() < MAX_RUN) sb.append((char) b);
                    } else if (sb.length() > MIN) {
                        emitRun(sb, w, r, 3);
                    }
                }
            }
            if (i < n) pending = d[i] & 0xFF;
        }

        void finish() throws IOException {
            if (sb.length() > MIN) emitRun(sb, w, r, little ? 2 : 3);
            pending = -1;
        }
    }

    private static void emitRun(StringBuilder sb, Writer w, Result r, int kind) throws IOException {
        String s = sb.toString();
        sb.setLength(0);
        if (s.length() <= MIN) return;
        String tag = kind == 0 ? "A" : kind == 1 ? "U8" : kind == 2 ? "U16LE" : "U16BE";
        int emitted = emit(w, s, tag);
        if (emitted > 0) {
            if (kind == 0) r.ascii++;
            else if (kind == 1) r.utf8++;
            else r.utf16++;
            r.encoded += emitted - 1;
        }
    }

    /* ---------------------------------------------------- decoded payloads */

    private static int emit(Writer w, String s, String tag) throws IOException {
        if (s == null || s.length() <= MIN) return 0;
        w.write('[');
        w.write(tag);
        w.write("] ");
        w.write(s.replace('\n', ' ').replace('\r', ' '));
        w.write('\n');
        int decoded = decodes(s) ? writeDecoded(w, s) : 0;
        return 1 + decoded;
    }

    /** True when a run is dense enough to be an encoded payload. */
    private static boolean decodes(String s) {
        if (s.length() < 8 || s.length() > 512) return false;
        if (s.indexOf(' ') >= 0) return false;
        return looksBase64(s) || looksHex(s);
    }

    private static int writeDecoded(Writer w, String s) throws IOException {
        int count = 0;
        if (looksHex(s) && s.length() % 2 == 0) {
            byte[] b = hex(s);
            String text = readableText(b);
            if (text != null) {
                w.write("[HEX] ");
                w.write(text);
                w.write('\n');
                count++;
            }
        }
        if (looksBase64(s)) {
            try {
                String normalized = s.replace('-', '+').replace('_', '/');
                int pad = (4 - normalized.length() % 4) % 4;
                for (int i = 0; i < pad; i++) normalized += '=';
                byte[] b = Base64.getDecoder().decode(normalized);
                String text = readableText(b);
                if (text != null) {
                    w.write("[B64] ");
                    w.write(text);
                    w.write('\n');
                    count++;
                }
            } catch (Throwable ignored) {
            }
        }
        return count;
    }

    private static boolean looksBase64(String s) {
        int letters = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '+' || c == '/' || c == '=' || c == '-' || c == '_';
            if (!ok) return false;
            if (Character.isLetter(c)) letters++;
        }
        return letters >= s.length() * 0.6;
    }

    private static boolean looksHex(String s) {
        if (s.length() < 8 || s.length() % 2 != 0) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) return false;
        }
        return true;
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    /** Returns the decoded payload only when it is mostly readable text. */
    private static String readableText(byte[] b) {
        if (b == null || b.length < 4) return null;
        StringBuilder sb = new StringBuilder(b.length);
        int printable = 0;
        for (byte value : b) {
            int c = value & 0xFF;
            if (c >= 0x20 && c < 0x7F) {
                printable++;
                sb.append((char) c);
            } else if (c == '\n' || c == '\r' || c == '\t') {
                printable++;
                sb.append(' ');
            } else {
                return null;
            }
        }
        if (printable < b.length * 0.9) return null;
        String out = sb.toString().trim();
        if (out.length() < 4) return null;
        int letters = 0;
        for (int i = 0; i < out.length(); i++) {
            if (Character.isLetter(out.charAt(i))) letters++;
        }
        return letters >= out.length() * 0.4 ? out : null;
    }

    private static boolean printableAscii(int c) {
        return c >= 0x20 && c < 0x7F;
    }

    private static boolean readable(int cp) {
        if (cp >= 0x20 && cp < 0x7F) return true;
        if (cp == '\t' || cp == '\n' || cp == '\r') return true;
        return Character.isLetterOrDigit(cp) || (cp >= 0x2000 && cp <= 0x2BFF);
    }
}
