package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 5.1.0 regression tests for the new Trial DEX search and raw asset extractor. */
public class FreeToolsTest {

    @Test
    public void dexSearchOnlyReadsDexStringTables() throws Exception {
        byte[] dex = resource("/sample.dex");
        List<String> strings = DexStrings.readStrings(dex);
        assertFalse(strings.isEmpty());
        String query = null;
        for (String value : strings) {
            if (value != null && value.length() >= 4) {
                query = value;
                break;
            }
        }
        assertTrue("fixture must contain a searchable string", query != null);

        File apk = tempFile(".apk");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk));
        zip.putNextEntry(new ZipEntry("classes.dex"));
        zip.write(dex);
        zip.closeEntry();
        zip.putNextEntry(new ZipEntry("assets/notes.txt"));
        zip.write(("not-a-dex " + query).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        zip.close();

        FreeTools.DexSearch found = FreeTools.dexStrings(apk, query);
        assertEquals(strings.size(), found.entries);
        assertTrue(found.hits >= 1);
        assertTrue(found.report.contains("classes.dex"));

        FreeTools.DexSearch missing = FreeTools.dexStrings(apk, "definitely-not-in-dex-5.1");
        assertEquals(0, missing.hits);
    }

    @Test
    public void rawAssetsKeepBytesAndRejectTraversal() throws Exception {
        File apk = tempFile(".apk");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk));
        zip.putNextEntry(new ZipEntry("assets/res/raw/config.bin"));
        zip.write(new byte[]{0, 1, 2, 3, 4});
        zip.closeEntry();
        zip.putNextEntry(new ZipEntry("assets/../../escape.txt"));
        zip.write("blocked".getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        zip.close();

        File dir = tempDir();
        FreeTools.AssetExtract result = FreeTools.extractAssets(apk, dir);
        assertEquals("", result.error);
        assertEquals(1, result.files);
        assertEquals(5, result.bytes);
        assertTrue(new File(dir, "res/raw/config.bin").isFile());
        assertFalse(new File(dir.getParentFile(), "escape.txt").exists());
    }

    private static byte[] resource(String name) throws Exception {
        try (InputStream in = FreeToolsTest.class.getResourceAsStream(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static File tempFile(String suffix) throws Exception {
        File file = File.createTempFile("juzoor-free", suffix);
        file.deleteOnExit();
        return file;
    }

    private static File tempDir() throws Exception {
        File dir = File.createTempFile("juzoor-assets", "");
        assertTrue(dir.delete());
        assertTrue(dir.mkdirs());
        dir.deleteOnExit();
        return dir;
    }
}
