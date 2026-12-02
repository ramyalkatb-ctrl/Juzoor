package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 5.7.1 regression test for the on-device signing failure reported as
 * {@code Failed to sign using signer "JUZOOR"}.
 *
 * <p>A JAR (v1) signature cannot represent an entry name containing a newline;
 * v2/v3 can. That reproduces the same class of provider/format failure seen on
 * devices without needing Android's keystore provider, and proves that the
 * repackager retries without v1 instead of failing the whole patch.</p>
 */
public class ApkSigningTest {

    @Test
    public void retriesWithoutV1WhenTheJarSignatureCannotBeBuilt() throws Exception {
        File input = File.createTempFile("juzoor-v1-failure", ".apk");
        input.deleteOnExit();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(input))) {
            entry(zip, "AndroidManifest.xml", new byte[]{0});
            entry(zip, "assets/ok.txt", "ok".getBytes("UTF-8"));
            // The newline is legal in a ZIP entry but not in a JAR manifest.
            entry(zip, "assets/bad\n.txt", "bad".getBytes("UTF-8"));
        }

        File output = File.createTempFile("juzoor-v1-fallback", ".apk");
        output.deleteOnExit();
        ApkSigning.SignOptions options = new ApkSigning.SignOptions();
        options.v1 = true;
        options.v2 = true;
        options.v3 = true;
        options.minSdk = 26;
        options.keystore = new File("res/raw/juzoor_signing.p12");
        options.storePass = "juzoor";
        options.keyPass = "juzoor";
        options.alias = "juzoor";

        ApkSigning.SignResult result = ApkSigning.sign(input, output, options, null);

        assertTrue(result.error, result.success);
        assertTrue("v1 should have failed first", result.v1Dropped);
        assertFalse(result.fallbackError.isEmpty());
        assertTrue(result.verifiedV2 || result.verifiedV3);
        assertTrue(result.describe(), result.describe().contains("v1 skipped"));
        assertTrue(output.isFile() && output.length() > 0);
    }

    private static void entry(ZipOutputStream zip, String name, byte[] data) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
}
