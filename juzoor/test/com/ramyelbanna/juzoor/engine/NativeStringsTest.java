package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class NativeStringsTest {

    private static int count(String text, String needle) {
        int n = 0;
        int at = 0;
        while ((at = text.indexOf(needle, at)) >= 0) {
            n++;
            at += needle.length();
        }
        return n;
    }

    @Test
    public void keepsRepeatedRuns() throws Exception {
        File so = File.createTempFile("native-dup", ".so");
        FileOutputStream out = new FileOutputStream(so);
        out.write("repeat_me\u0000repeat_me\u0000".getBytes(StandardCharsets.US_ASCII));
        out.close();
        File strings = File.createTempFile("native-dup", ".txt");
        NativeStrings.Result r = NativeStrings.scan(so, strings, false);
        String text = new String(java.nio.file.Files.readAllBytes(strings.toPath()),
                StandardCharsets.UTF_8);
        int hits = 0;
        int at = 0;
        while ((at = text.indexOf("repeat_me", at)) >= 0) {
            hits++;
            at += "repeat_me".length();
        }
        assertTrue("both occurrences must be emitted", hits >= 2);
        assertTrue(r.total >= 2);
    }

    @Test
    public void keepsBoundaryStraddlingRunWhole() throws Exception {
        int chunk = 256 * 1024;
        int run = 300;
        byte[] data = new byte[chunk + run];
        for (int i = 0; i < run; i++) data[chunk - 150 + i] = 'A';
        File so = File.createTempFile("native-boundary", ".so");
        FileOutputStream out = new FileOutputStream(so);
        out.write(data);
        out.close();
        File strings = File.createTempFile("native-boundary", ".txt");
        NativeStrings.Result r = NativeStrings.scan(so, strings, false);
        String text = new String(java.nio.file.Files.readAllBytes(strings.toPath()),
                StandardCharsets.UTF_8);
        StringBuilder expected = new StringBuilder(run);
        for (int i = 0; i < run; i++) expected.append('A');
        assertEquals("the crossing run must be emitted once, whole",
                1, count(text, expected.toString()));
        assertTrue(r.total >= 1);
    }

    @Test
    public void recoversAsciiUtf16Base64AndHex() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write("secret_ascii_value\u0000".getBytes(StandardCharsets.US_ASCII));
        for (char c : "secret_utf16_text".toCharArray()) {
            bytes.write(c);
            bytes.write(0);
        }
        bytes.write(new byte[]{0, 0});
        bytes.write(Base64.getEncoder().encode("secret_base64_payload".getBytes(StandardCharsets.US_ASCII)));
        bytes.write((byte) 0);
        StringBuilder hex = new StringBuilder();
        for (byte b : "secret_hex_payload".getBytes(StandardCharsets.US_ASCII)) {
            hex.append(String.format("%02x", b));
        }
        bytes.write(hex.toString().getBytes(StandardCharsets.US_ASCII));
        bytes.write((byte) 0);
        File so = File.createTempFile("native", ".so");
        FileOutputStream out = new FileOutputStream(so);
        out.write(bytes.toByteArray());
        out.close();
        File outFile = File.createTempFile("strings", ".txt");
        NativeStrings.Result r = NativeStrings.scan(so, outFile, false);
        String text = new String(java.nio.file.Files.readAllBytes(outFile.toPath()), StandardCharsets.UTF_8);
        assertTrue(text.contains("[A] secret_ascii_value"));
        assertTrue(text.contains("[U16LE]"));
        assertTrue(text.contains("secret_utf16_text"));
        assertTrue(text.contains("[B64] secret_base64_payload"));
        assertTrue(text.contains("[HEX] secret_hex_payload"));
        assertTrue(r.total >= 4);
    }
}
