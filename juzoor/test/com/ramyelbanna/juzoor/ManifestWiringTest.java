package com.ramyelbanna.juzoor;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** 5.9.0 guard: every screen started by class name must be in the manifest. */
public class ManifestWiringTest {

    @Test
    public void sideBySideScreenAndInstallReceiverAreDeclared() throws Exception {
        String xml = new String(Files.readAllBytes(
                new File("AndroidManifest.xml").toPath()), StandardCharsets.UTF_8);
        assertTrue("ParallelInstallActivity must be declared",
                xml.contains("android:name=\".ParallelInstallActivity\""));
        assertTrue("InstallResultReceiver must be declared",
                xml.contains("android:name=\".InstallResultReceiver\""));
        assertTrue("REQUEST_INSTALL_PACKAGES must be declared",
                xml.contains("android.permission.REQUEST_INSTALL_PACKAGES"));
    }
}
