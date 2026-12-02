package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** 5.2.0 regression test for whole-entry replacements and additions. */
public class RepackagerReplacementTest {

    @Test
    public void replacesExistingEntriesAndAppendsNewOnes() throws Exception {
        File keystore = new File("res/raw/juzoor_signing.p12");
        assertTrue("bundled test keystore must exist at " + keystore.getAbsolutePath(),
                keystore.isFile());

        File input = File.createTempFile("juzoor-repack", ".apk");
        input.deleteOnExit();
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(input));
        entry(zip, "assets/old.txt", "old");
        entry(zip, "res/raw/picture.png", "old-picture");
        entry(zip, "AndroidManifest.xml", "manifest");
        zip.close();

        File output = File.createTempFile("juzoor-repack-out", ".apk");
        output.deleteOnExit();
        Repackager.Options options = new Repackager.Options();
        options.v1 = false;
        options.v2 = true;
        options.v3 = true;
        options.minSdk = 26;
        options.keystore = keystore;
        options.storePass = "juzoor";
        options.keyPass = "juzoor";
        options.alias = "juzoor";
        options.replacements.put("assets/old.txt", "new".getBytes(StandardCharsets.UTF_8));
        options.replacements.put("assets/added.bin", new byte[]{9, 8, 7});

        Repackager.Result result = Repackager.run(input, output, options, null);
        assertTrue(result.error, result.success);
        assertEquals(2, result.filesPatched);
        assertTrue(result.output.isFile());
        // 5.7.1 - the on-device default is v2+v3.  v1 is only attempted when
        // the user enables it, and ApkSigning retries without it on devices
        // whose key provider cannot build the JAR signature.
        assertTrue(result.signature, result.signature.contains("v2"));
        assertTrue(result.signature, result.signature.contains("v3"));
        assertTrue(result.signature, !result.signature.contains("v1 skipped"));

        ZipFile out = new ZipFile(output);
        try {
            assertArrayEquals("new".getBytes(StandardCharsets.UTF_8),
                    read(out, "assets/old.txt"));
            assertArrayEquals(new byte[]{9, 8, 7}, read(out, "assets/added.bin"));
            assertArrayEquals("old-picture".getBytes(StandardCharsets.UTF_8),
                    read(out, "res/raw/picture.png"));
        } finally {
            out.close();
        }
    }

    private static void entry(ZipOutputStream zip, String name, String value) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static byte[] read(ZipFile zip, String name) throws Exception {
        ZipEntry entry = zip.getEntry(name);
        assertTrue("missing " + name, entry != null);
        InputStream in = zip.getInputStream(entry);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
