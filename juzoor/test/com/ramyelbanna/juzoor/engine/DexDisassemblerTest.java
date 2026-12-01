package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.ramyelbanna.juzoor.core.LogManager;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Guards the 4.6.0 "no partial-class warning" contract. */
public class DexDisassemblerTest {

    @Test
    public void fixtureDisassemblesWithoutWarnings() throws Exception {
        File smali = tempDir();
        CapturingSink sink = new CapturingSink();
        DexDisassembler dis = new DexDisassembler(resource("/multi.dex"), smali, sink);
        dis.disassemble();

        assertTrue("fixture must contain classes", dis.getClassCount() > 0);
        for (String line : sink.logs) {
            assertFalse("no partial-class warning may reach the UI: " + line,
                    line.contains("partially recovered"));
            assertFalse("4.6.0 recovers malformed blocks as SUCCESS, not WARN: " + line,
                    line.startsWith(LogManager.WARN));
        }
        File[] files = smali.listFiles();
        assertTrue(files != null && files.length > 0);
    }

    @Test
    public void formatsStaticValueInitializers() throws Exception {
        File smali = tempDir();
        DexDisassembler dis = new DexDisassembler(resource("/static-values.dex"), smali, new CapturingSink());
        dis.disassemble();

        File file = find(smali, "StaticValues.smali");
        assertTrue("StaticValues.smali missing", file != null && file.isFile());
        String text = new String(java.nio.file.Files.readAllBytes(file.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text, text.contains("I:I = 42"));
        assertTrue(text, text.contains("S:Ljava/lang/String; = \"hello\""));
        assertTrue(text, text.contains("B:Z = true"));
        assertTrue(text, text.contains("L:J = 1234567890123L"));
        assertTrue(text, text.contains("D:D = 1.5"));
        assertTrue(text, text.contains("F:F = 2.5f"));
        assertTrue(text, text.contains("BY:B = 7"));
        assertTrue(text, text.contains("SH:S = 8"));
        assertTrue(text, text.contains("C:C = '\\u0041'"));
        assertTrue(text, text.contains("N:Ljava/lang/String; = null"));
        assertTrue(text, text.contains("NEG_INT:I = -2"));
        assertTrue(text, text.contains("NEG_SHORT:S = -3"));
        assertTrue(text, text.contains("NEG_LONG:J = -4L"));
    }

    private static File find(File dir, String name) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (f.isDirectory()) {
                File found = find(f, name);
                if (found != null) return found;
            } else if (f.getName().equals(name)) {
                return f;
            }
        }
        return null;
    }

    private static byte[] resource(String name) throws Exception {
        InputStream in = DexDisassemblerTest.class.getResourceAsStream(name);
        assertTrue("missing fixture " + name, in != null);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static File tempDir() throws Exception {
        File dir = File.createTempFile("juzoor-smali", "");
        assertTrue(dir.delete());
        assertTrue(dir.mkdirs());
        dir.deleteOnExit();
        return dir;
    }

    private static final class CapturingSink implements LogSink {
        final List<String> logs = new ArrayList<>();

        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public void log(String level, String message) {
            logs.add(level + " " + message);
        }

        @Override
        public void progress(int percent, String stage) {
        }
    }
}
