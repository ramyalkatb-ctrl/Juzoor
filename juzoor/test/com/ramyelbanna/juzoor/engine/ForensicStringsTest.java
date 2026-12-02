package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

public class ForensicStringsTest {

    @Test
    public void scansEveryUncoveredFileAndKeepsDuplicates() throws Exception {
        File root = tempDir();
        File assets = new File(root, "assets");
        assertTrue(assets.mkdirs());
        write(new File(assets, "one.bin"), "same-value\u0000same-value");
        write(new File(assets, "two.bin"), "same-value");
        File covered = new File(assets, "already.dex");
        write(covered, "should-not-be-scanned");

        Set<String> skip = new HashSet<>();
        skip.add(covered.getCanonicalPath());
        File analysis = tempDir();
        ForensicStrings.Report report = ForensicStrings.scan(root, analysis, skip, 0, null);

        assertEquals(2, report.files);
        assertEquals(0, report.failures);
        assertTrue("duplicate values must be counted", report.strings >= 3);
        assertTrue(report.output.isFile());
        String dump = new String(java.nio.file.Files.readAllBytes(report.output.toPath()),
                StandardCharsets.UTF_8);
        assertTrue(dump.contains("assets/one.bin"));
        assertTrue(dump.contains("assets/two.bin"));
        assertTrue(dump.contains("100% extracted") || dump.contains("Juzoor 5.7.0"));
        assertTrue("covered file must be skipped", !dump.contains("should-not-be-scanned"));
    }

    private static void write(File file, String value) throws Exception {
        FileOutputStream out = new FileOutputStream(file);
        out.write(value.getBytes(StandardCharsets.ISO_8859_1));
        out.close();
    }

    private static File tempDir() throws Exception {
        File dir = File.createTempFile("juzoor-forensic", "");
        assertTrue(dir.delete());
        assertTrue(dir.mkdirs());
        dir.deleteOnExit();
        return dir;
    }
}
