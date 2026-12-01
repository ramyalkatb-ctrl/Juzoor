package com.ramyelbanna.juzoor.engine;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Juzoor 4.6.0 — the deep forensic pass.
 *
 * <p>DEX, ELF/PE/Mach-O and resources.arsc already have dedicated extractors.
 * This class walks every remaining file in the unpacked archive — assets,
 * unknown binaries, packed payloads, XML, databases, media containers and
 * extension-less blobs — and streams each one through
 * {@link StringExtractor}.  Files that the dedicated engines already covered
 * are skipped by absolute path so the same bytes are never scanned twice in
 * one run.</p>
 *
 * <p>Output is a single {@code analysis/strings/forensic-strings.txt} file.
 * A 100 MB asset cannot grow the heap because the extractor never buffers more
 * than one 256 KB window.</p>
 */
public final class ForensicStrings {

    private static final int NOTIFY_EVERY = 8;

    public static final class Report {
        public int files;
        public int strings;
        public int ascii;
        public int utf8;
        public int utf16;
        public int encoded;
        public int failures;
        public long bytes;
        public File output;
    }

    private ForensicStrings() {
    }

    /**
     * @param root          unpacked APK directory to walk
     * @param analysisDir   project/analysis directory
     * @param covered       absolute paths already handled by DEX/ELF/ARSC engines
     * @param baseExtracted strings already extracted before this pass
     * @param log           progress sink (may be null)
     */
    public static Report scan(File root, File analysisDir, Set<String> covered,
                              int baseExtracted, LogSink log) throws IOException {
        Report report = new Report();
        if (root == null || !root.isDirectory()) return report;
        File dir = new File(analysisDir, "strings");
        if (!dir.exists()) dir.mkdirs();
        report.output = new File(dir, "forensic-strings.txt");

        List<File> files = new ArrayList<>();
        collect(root, files, covered == null ? new HashSet<String>() : covered);
        Collections.sort(files, new java.util.Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getAbsolutePath().compareTo(b.getAbsolutePath());
            }
        });

        Writer writer = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(report.output, false), StandardCharsets.UTF_8), 1 << 16);
        try {
            writer.write("# Juzoor 4.7.0 forensic deep scan\n");
            writer.write("# scope: every file not covered by the DEX / ELF / ARSC engines\n");
            writer.write("# minimum length: 0 · duplicates kept\n");
            writer.write("# files: " + files.size() + "\n");
            writer.write("# ---------------------------------------------------------------\n\n");
            for (int i = 0; i < files.size(); i++) {
                if (log != null) {
                    if (log.isCancelled()) throw new ZipUtil.CancelledException();
                    if (log.isPaused()) {
                        // The service handles the paused state between files;
                        // do not busy-wait inside the scanner.
                        while (log.isPaused() && !log.isCancelled()) {
                            try {
                                Thread.sleep(100L);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                throw new ZipUtil.CancelledException();
                            }
                        }
                    }
                }
                File file = files.get(i);
                String rel = relative(root, file);
                if (log != null) log.file(rel, 72);
                StringExtractor.Result one = StringExtractor.scanInto(file, writer, rel);
                report.files++;
                report.bytes += one.bytes;
                if (one.error != null) {
                    report.failures++;
                    if (log != null) log.log(LogManager.WARN,
                            "Forensic scan skipped " + rel + ": " + one.error);
                } else {
                    report.strings += one.total;
                    report.ascii += one.ascii;
                    report.utf8 += one.utf8;
                    report.utf16 += one.utf16le + one.utf16be;
                    report.encoded += one.encoded;
                }
                if (log != null && (i % NOTIFY_EVERY == 0 || i == files.size() - 1)) {
                    log.strings(baseExtracted + report.strings, baseExtracted + report.strings);
                }
            }
            writer.write("\n# [JUZOOR] completed: " + report.files + " files, "
                    + report.strings + " strings, " + report.failures + " failed\n");
            writer.flush();
        } finally {
            writer.close();
        }
        if (log != null) {
            String status = report.failures == 0 ? "100% extracted" : "incomplete";
            log.log(report.failures == 0 ? LogManager.SUCCESS : LogManager.WARN,
                    "Forensic deep scan: " + report.strings + " strings from "
                            + report.files + " file(s) (" + status + ", "
                            + report.failures + " failed)");
        }
        return report;
    }

    private static void collect(File file, List<File> out, Set<String> covered) {
        if (file == null) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) return;
            for (File child : children) {
                collect(child, out, covered);
            }
            return;
        }
        if (!file.isFile()) return;
        String path = normalize(file);
        if (covered.contains(path)) return;
        out.add(file);
    }

    private static String normalize(File file) {
        try {
            return file.getCanonicalPath();
        } catch (IOException e) {
            return file.getAbsolutePath();
        }
    }

    private static String relative(File root, File file) {
        String base;
        try {
            base = root.getCanonicalPath();
        } catch (IOException e) {
            base = root.getAbsolutePath();
        }
        String path;
        try {
            path = file.getCanonicalPath();
        } catch (IOException e) {
            path = file.getAbsolutePath();
        }
        if (path.startsWith(base)) {
            path = path.substring(base.length());
            while (path.startsWith(File.separator)) path = path.substring(1);
        }
        return path.replace(File.separatorChar, '/');
    }
}
