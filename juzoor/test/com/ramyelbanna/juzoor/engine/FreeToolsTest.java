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

/** Regression tests for the Trial DEX/asset tools and the 5.2.0 size/native views. */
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

    @Test
    public void nativeLibrariesReadAbiAndElfMachine() throws Exception {
        File apk = tempFile(".apk");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk));
        zip.putNextEntry(new ZipEntry("lib/arm64-v8a/libdemo.so"));
        byte[] elf = new byte[64];
        elf[0] = 0x7F;
        elf[1] = 'E';
        elf[2] = 'L';
        elf[3] = 'F';
        elf[4] = 2;
        elf[18] = (byte) 0xB7;
        zip.write(elf);
        zip.closeEntry();
        zip.putNextEntry(new ZipEntry("assets/not-a-lib.txt"));
        zip.write("x".getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        zip.close();

        List<FreeTools.NativeLib> libs = FreeTools.nativeLibraries(apk);
        assertEquals(1, libs.size());
        assertEquals("lib/arm64-v8a/libdemo.so", libs.get(0).path);
        assertEquals("arm64-v8a", libs.get(0).abi);
        assertEquals(64, libs.get(0).bits);
        assertEquals("AArch64", libs.get(0).machine);
        assertTrue(libs.get(0).elf);
    }

    @Test
    public void sizeBreakdownClassifiesEveryArchiveCategory() throws Exception {
        File apk = tempFile(".apk");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk));
        writeEntry(zip, "classes.dex", 100);
        writeEntry(zip, "resources.arsc", 20);
        writeEntry(zip, "res/layout/main.xml", 30);
        writeEntry(zip, "assets/data.bin", 40);
        writeEntry(zip, "lib/arm64-v8a/libx.so", 50);
        writeEntry(zip, "META-INF/MANIFEST.MF", 10);
        writeEntry(zip, "unknown.bin", 5);
        zip.close();

        FreeTools.SizeBreakdown sizes = FreeTools.sizeBreakdown(apk);
        assertEquals(100, sizes.dex);
        assertEquals(50, sizes.resources);
        assertEquals(40, sizes.assets);
        assertEquals(50, sizes.nativeLibs);
        assertEquals(10, sizes.meta);
        assertEquals(5, sizes.other);
        assertEquals(255, sizes.total);
        assertEquals(7, sizes.entries);
        assertTrue(sizes.report.contains("DEX"));
    }

    private static void writeEntry(ZipOutputStream zip, String name, int bytes) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(new byte[bytes]);
        zip.closeEntry();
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
