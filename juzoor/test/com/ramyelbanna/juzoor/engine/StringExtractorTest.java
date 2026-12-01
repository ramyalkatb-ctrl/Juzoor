package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/** 4.6.0 regression tests for the zero-limit, duplicate-preserving scanner. */
public class StringExtractorTest {

    @Test
    public void keepsEveryDuplicateAndOneCharacterRun() throws Exception {
        File in = tempFile("duplicates.bin");
        FileOutputStream out = new FileOutputStream(in);
        out.write("dup\u0000dup\u0000A\u0000".getBytes(StandardCharsets.ISO_8859_1));
        out.close();

        StringWriter dump = new StringWriter();
        StringExtractor.Result r = StringExtractor.scanInto(in, dump, "duplicates.bin");
        String text = dump.toString();

        assertFalse(text.contains("failed"));
        assertTrue("one-character run must be kept", text.contains("A"));
        assertTrue("duplicate must be written more than once", count(text, "dup") >= 2);
        assertTrue("all emitted runs must be counted", r.total >= 3);
        assertEquals(0, StringExtractor.MIN_LENGTH);
    }

    @Test
    public void doesNotReEmitRunsInsideTheWindowOverlap() throws Exception {
        int chunk = 256 * 1024;
        byte[] data = new byte[chunk + 1];
        byte[] marker = "BOUND".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(marker, 0, data, chunk - 8, marker.length);
        File in = tempFile("boundary.bin");
        FileOutputStream out = new FileOutputStream(in);
        out.write(data);
        out.close();

        StringWriter dump = new StringWriter();
        StringExtractor.scanInto(in, dump, "boundary.bin");
        assertEquals("a run fully inside the carried overlap must be emitted once",
                1, count(dump.toString(), "BOUND"));
    }

    @Test
    public void keepsBoundaryStraddlingRunWhole() throws Exception {
        int chunk = 256 * 1024;
        int run = 300;
        byte[] data = new byte[chunk + run];
        for (int i = 0; i < run; i++) data[chunk - 150 + i] = 'A';
        File in = tempFile("straddle.bin");
        FileOutputStream out = new FileOutputStream(in);
        out.write(data);
        out.close();

        StringWriter dump = new StringWriter();
        StringExtractor.Result r = StringExtractor.scanInto(in, dump, "straddle.bin");
        StringBuilder expected = new StringBuilder(run);
        for (int i = 0; i < run; i++) expected.append('A');
        String text = dump.toString();
        assertEquals("the crossing run must be emitted once, whole",
                1, count(text, expected.toString()));
        assertTrue(r.total >= 1);
    }

    @Test
    public void streamsIntoSharedWriterWithoutHeaderOnlyFile() throws Exception {
        File in = tempFile("asset.bin");
        FileOutputStream out = new FileOutputStream(in);
        out.write("forensic-value".getBytes(StandardCharsets.US_ASCII));
        out.close();

        StringWriter shared = new StringWriter();
        StringExtractor.Result r = StringExtractor.scanInto(in, shared, "assets/asset.bin");
        String text = shared.toString();
        assertTrue(text.contains("# source: assets/asset.bin"));
        assertTrue(text.contains("forensic-value"));
        assertTrue(text.contains("# total:"));
        assertFalse(r.total == 0);
    }

    private static int count(String text, String needle) {
        int n = 0;
        int at = 0;
        while ((at = text.indexOf(needle, at)) >= 0) {
            n++;
            at += needle.length();
        }
        return n;
    }

    private static File tempFile(String suffix) throws Exception {
        File f = File.createTempFile("juzoor-str", "-" + suffix);
        f.deleteOnExit();
        return f;
    }
}
