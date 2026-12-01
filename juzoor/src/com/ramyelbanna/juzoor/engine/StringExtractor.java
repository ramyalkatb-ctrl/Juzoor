package com.ramyelbanna.juzoor.engine;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * Unrestricted string extractor for DEX, ELF/PE/Mach-O and any other binary.
 *
 * <p>Juzoor 4.6.0 keeps every minimum-length filter removed. A one character literal
 * is still a literal: single letter keys, format specifiers such as {@code %s},
 * one byte opcodes and one glyph asset names all matter during reversing. The
 * extractor therefore emits <em>every</em> printable run it can find, in four
 * passes over each 256 KB window:</p>
 *
 * <ol>
 *   <li>ASCII / Latin-1 printable runs,</li>
 *   <li>strictly validated UTF-8 sequences (Arabic, CJK, emoji included),</li>
 *   <li>UTF-16LE runs,</li>
 *   <li>UTF-16BE runs.</li>
 * </ol>
 *
 * <p>Juzoor 4.6.0 removes the dedupe filter: if the same literal appears one
 * hundred times, it is written and counted one hundred times. Nothing is
 * buffered beyond a single window, so a 300 MB library is processed in
 * constant memory. Strings are streamed straight to disk and the total count
 * is reported exactly.</p>
 */
public final class StringExtractor {

    /** No minimum length. Kept as a named constant so callers can see the intent. */
    public static final int MIN_LENGTH = 0;

    private static final int CHUNK = 256 * 1024;
    private static final int MAX_RUN = 32 * 1024;

    private StringExtractor() {
    }

    /** Per-file statistics. */
    public static final class Result {
        public int ascii;
        public int utf8;
        public int utf16le;
        public int utf16be;
        public int encoded;
        public int total;
        public long bytes;
        public File file;
        public String error;

        public String summary() {
            if (error != null) {
                return "extraction failed: " + error;
            }
            return total + " strings (" + ascii + " ascii, " + utf8 + " utf8, "
                    + utf16le + " utf16le, " + utf16be + " utf16be, "
                    + encoded + " encoded) from " + bytes + " bytes";
        }
    }

    /**
     * Scans {@code in} and writes every recovered string to {@code out}.
     * The file is truncated first and a short header is written.
     */
    public static Result scan(File in, File out) {
        Result r = new Result();
        r.file = in;
        if (in == null || !in.isFile()) {
            r.error = "not a file";
            LogManager.w("StringExtractor: " + r.error);
            return r;
        }
        Writer w = null;
        try {
            w = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(out, false), StandardCharsets.UTF_8), 1 << 16);
            w.write("# Juzoor 4.7.0 unrestricted forensic string dump\n");
            w.write("# source: " + in.getName() + "\n");
            w.write("# minimum length: " + MIN_LENGTH + " (none) \u00b7 duplicates kept\n");
            w.write("# ---------------------------------------------------------------\n");
            scanFile(in, w, r);
            w.flush();
            LogManager.i("StringExtractor: " + r.summary());
        } catch (IOException e) {
            r.error = e.getMessage() == null ? e.toString() : e.getMessage();
            LogManager.e("StringExtractor: " + r.error);
        } catch (OutOfMemoryError e) {
            // Defensive: the streaming design should never hit this.
            r.error = "out of memory";
            LogManager.e("StringExtractor: out of memory");
        } finally {
            closeQuietly(w);
        }
        return r;
    }

    /**
     * Streams one file into an already-open forensic dump.  The caller owns the
     * writer, so thousands of files can share a single output file without a
     * per-file buffer or a second copy on disk.  The per-file total is returned
     * and a short header/footer is written around the runs.
     */
    public static Result scanInto(File in, Writer w, String label) {
        Result r = new Result();
        r.file = in;
        if (in == null || !in.isFile()) {
            r.error = "not a file";
            return r;
        }
        try {
            w.write("# source: " + (label == null ? in.getName() : label) + "\n");
            scanFile(in, w, r);
            w.write("# total: " + r.total + " strings, " + r.bytes + " bytes\n\n");
            w.flush();
        } catch (IOException e) {
            r.error = e.getMessage() == null ? e.toString() : e.getMessage();
            LogManager.e("StringExtractor: " + r.error);
        } catch (OutOfMemoryError e) {
            r.error = "out of memory";
            LogManager.e("StringExtractor: out of memory");
        }
        return r;
    }

    /** Shared streaming core; keeps no cross-file state and no dedupe set. */
    private static void scanFile(File in, Writer w, Result r) throws IOException {
        InputStream is = null;
        try {
            is = new BufferedInputStream(new FileInputStream(in), CHUNK);
            AsciiState ascii = new AsciiState(w, r);
            Utf8State utf8 = new Utf8State(w, r);
            Utf16State le0 = new Utf16State(w, r, true, 0);
            Utf16State le1 = new Utf16State(w, r, true, 1);
            Utf16State be0 = new Utf16State(w, r, false, 0);
            Utf16State be1 = new Utf16State(w, r, false, 1);
            byte[] buf = new byte[CHUNK];
            int read;
            while ((read = is.read(buf)) > 0) {
                r.bytes += read;
                ascii.accept(buf, read);
                utf8.accept(buf, read);
                le0.accept(buf, read);
                le1.accept(buf, read);
                be0.accept(buf, read);
                be1.accept(buf, read);
            }
            ascii.finish();
            utf8.finish();
            le0.finish();
            le1.finish();
            be0.finish();
            be1.finish();
        } finally {
            closeQuietly(is);
        }
    }

    /** In-memory variant used by the DEX pipeline and the UI preview. */
    public static Result scan(byte[] data, File out) {
        Result r = new Result();
        r.file = out;
        if (data == null) {
            r.error = "no data";
            return r;
        }
        r.bytes = data.length;
        Writer w = null;
        try {
            w = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(out, false), StandardCharsets.UTF_8), 1 << 16);
            w.write("# Juzoor 4.7.0 unrestricted forensic string dump\n");
            w.write("# bytes: " + data.length + "\n");
            w.write("# minimum length: " + MIN_LENGTH + " (none) \u00b7 duplicates kept\n");
            w.write("# ---------------------------------------------------------------\n");
            AsciiState ascii = new AsciiState(w, r);
            Utf8State utf8 = new Utf8State(w, r);
            Utf16State le0 = new Utf16State(w, r, true, 0);
            Utf16State le1 = new Utf16State(w, r, true, 1);
            Utf16State be0 = new Utf16State(w, r, false, 0);
            Utf16State be1 = new Utf16State(w, r, false, 1);
            ascii.accept(data, data.length);
            utf8.accept(data, data.length);
            le0.accept(data, data.length);
            le1.accept(data, data.length);
            be0.accept(data, data.length);
            be1.accept(data, data.length);
            ascii.finish();
            utf8.finish();
            le0.finish();
            le1.finish();
            be0.finish();
            be1.finish();
            w.flush();
            LogManager.i("StringExtractor: " + r.summary());
        } catch (IOException e) {
            r.error = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally {
            closeQuietly(w);
        }
        return r;
    }

    /** Convenience: writes {@code <name>.strings.txt} next to the input. */
    public static Result extractTo(File in, File dir) {
        if (dir != null && !dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        File out = new File(dir, in.getName() + ".strings.txt");
        return scan(in, out);
    }

    // ------------------------------------------------------------------ passes

    /**
     * Streams ASCII runs.  A run that reaches the end of a window is kept in
     * {@code sb} and continued in the next window; it is never split or emitted
     * twice.
     */
    private static final class AsciiState {
        private final Writer w;
        private final Result r;
        private final StringBuilder sb = new StringBuilder();

        AsciiState(Writer w, Result r) {
            this.w = w;
            this.r = r;
        }

        void accept(byte[] b, int len) throws IOException {
            for (int i = 0; i < len; i++) {
                int c = b[i] & 0xFF;
                boolean printable = (c >= 0x20 && c <= 0x7E) || c == 0x09;
                if (printable) {
                    if (sb.length() < MAX_RUN) sb.append((char) c);
                } else if (sb.length() > 0) {
                    flushRun(sb, w, r, 0);
                }
            }
        }

        void finish() throws IOException {
            if (sb.length() > 0) flushRun(sb, w, r, 0);
        }
    }

    /**
     * Streams UTF-8 runs, carrying an unfinished run and up to three bytes of a
     * multi-byte sequence across window boundaries.
     */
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
            byte[] b = chunk;
            int n = len;
            if (pendingLen > 0) {
                byte[] work = new byte[pendingLen + len];
                System.arraycopy(pending, 0, work, 0, pendingLen);
                System.arraycopy(chunk, 0, work, pendingLen, len);
                b = work;
                n = work.length;
                pendingLen = 0;
            }
            int i = 0;
            while (i < n) {
                int c = b[i] & 0xFF;
                int need;
                int cp;
                if (c < 0x80) {
                    need = 0;
                    cp = c;
                } else if (c >= 0xC2 && c <= 0xDF) {
                    need = 1;
                    cp = c & 0x1F;
                } else if (c >= 0xE0 && c <= 0xEF) {
                    need = 2;
                    cp = c & 0x0F;
                } else if (c >= 0xF0 && c <= 0xF4) {
                    need = 3;
                    cp = c & 0x07;
                } else {
                    flushUtf8();
                    i++;
                    continue;
                }
                if (i + need >= n) {
                    int remain = Math.min(n - i, pending.length);
                    System.arraycopy(b, i, pending, 0, remain);
                    pendingLen = remain;
                    break;
                }
                boolean ok = true;
                for (int k = 1; k <= need; k++) {
                    int cc = b[i + k] & 0xFF;
                    if ((cc & 0xC0) != 0x80) {
                        ok = false;
                        break;
                    }
                    cp = (cp << 6) | (cc & 0x3F);
                }
                if (!ok || cp > 0x10FFFF || (cp >= 0xD800 && cp <= 0xDFFF)) {
                    flushUtf8();
                    i++;
                    continue;
                }
                boolean printable = cp == 0x09 || (cp >= 0x20 && cp != 0x7F);
                if (printable) {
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
            if (nonAscii && sb.length() > 0) flushRun(sb, w, r, 1);
            sb.setLength(0);
            nonAscii = false;
        }
    }

    /**
     * Streams one UTF-16 alignment.  The last byte of an odd-length window is
     * carried into the next window, so a code unit that crosses a window is
     * assembled exactly once.
     */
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
            byte[] b = chunk;
            int n = len;
            int start = phase;
            if (pending >= 0) {
                byte[] work = new byte[len + 1];
                work[0] = (byte) pending;
                System.arraycopy(chunk, 0, work, 1, len);
                b = work;
                n = work.length;
                start = 0;
                pending = -1;
            }
            int i = start;
            for (; i + 1 < n; i += 2) {
                int lo = b[i] & 0xFF;
                int hi = b[i + 1] & 0xFF;
                int unit = little ? (lo | (hi << 8)) : ((lo << 8) | hi);
                boolean printable = (unit >= 0x20 && unit <= 0x7E)
                        || (unit >= 0xA0 && unit <= 0x2FFF)
                        || (unit >= 0x0600 && unit <= 0x06FF)
                        || (unit >= 0x3040 && unit <= 0x9FFF);
                if (printable) {
                    if (sb.length() < MAX_RUN) sb.append((char) unit);
                } else if (sb.length() > 0) {
                    flushRun(sb, w, r, little ? 2 : 3);
                }
            }
            if (i < n) pending = b[i] & 0xFF;
        }

        void finish() throws IOException {
            if (sb.length() > 0) flushRun(sb, w, r, little ? 2 : 3);
            pending = -1;
        }
    }

    private static void flushRun(StringBuilder sb, Writer w, Result r, int kind)
            throws IOException {
        // No length or dedupe filter: a one-character literal is still a
        // literal, and a repeated value is written every time it occurs.
        String s = sb.toString();
        sb.setLength(0);
        if (s.isEmpty()) return;
        switch (kind) {
            case 0:
                r.ascii++;
                break;
            case 1:
                r.utf8++;
                break;
            case 2:
                r.utf16le++;
                break;
            default:
                r.utf16be++;
                break;
        }
        r.total++;
        w.write(escape(s));
        w.write('\n');
    }

    private static String escape(String s) {
        if (s.indexOf('\n') < 0 && s.indexOf('\r') < 0) {
            return s;
        }
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n') {
                out.append("\\n");
            } else if (c == '\r') {
                out.append("\\r");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Reads a whole file into memory, capped for safety. */
    public static byte[] read(File f, int cap) {
        InputStream is = null;
        try {
            is = new BufferedInputStream(new FileInputStream(f));
            ByteArrayOutputStream bos = new ByteArrayOutputStream(1 << 16);
            byte[] tmp = new byte[1 << 16];
            int n;
            int total = 0;
            while ((n = is.read(tmp)) > 0) {
                if (total + n > cap) {
                    bos.write(tmp, 0, cap - total);
                    break;
                }
                bos.write(tmp, 0, n);
                total += n;
            }
            return bos.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        } finally {
            closeQuietly(is);
        }
    }

    private static void closeQuietly(Object c) {
        try {
            if (c instanceof Writer) {
                ((Writer) c).close();
            } else if (c instanceof InputStream) {
                ((InputStream) c).close();
            }
        } catch (IOException ignored) {
            // closing a stream must never mask the real error
        }
    }
}
