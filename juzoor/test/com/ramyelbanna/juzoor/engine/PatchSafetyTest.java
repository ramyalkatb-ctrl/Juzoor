package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 5.7.0 tests for backups, restore, patch recipes and dry runs. */
public class PatchSafetyTest {

    @Test
    public void backupRoundTripKeepsTheOriginalNameAndMetadata() throws Exception {
        File work = Files.createTempDirectory("juzoor-safety").toFile();
        File source = new File(work, "My Game.apk");
        Files.write(source.toPath(), "original apk".getBytes(StandardCharsets.UTF_8));
        File backups = new File(work, "backups");

        PatchSafety.Backup backup = PatchSafety.createBackup(source, backups, "bool");
        assertTrue(backup.file.isFile());
        assertEquals("My Game.apk", backup.originalName);
        assertEquals("bool", backup.tool);
        assertEquals(source.length(), backup.bytes);

        List<PatchSafety.Backup> list = PatchSafety.list(backups);
        assertEquals(1, list.size());
        assertEquals("My Game.apk", list.get(0).originalName);

        File restored = PatchSafety.restore(backup, new File(work, "restored"));
        assertTrue(restored.isFile());
        assertEquals("My Game.apk", restored.getName());
        assertEquals("original apk", new String(Files.readAllBytes(restored.toPath()),
                StandardCharsets.UTF_8));

        PatchSafety.delete(backup);
        assertTrue(PatchSafety.list(backups).isEmpty());
    }

    @Test
    public void patchRecipePreservesNewlinesAndBackslashes() throws Exception {
        File work = Files.createTempDirectory("juzoor-patch").toFile();
        PatchSafety.Patch patch = new PatchSafety.Patch();
        patch.tool = "bool";
        patch.target = "C:\\games\\app.apk";
        patch.arg = "com.example.Player";
        patch.template = "god";
        patch.diff = "--- old\n+++ new\n+ const/4 v0, 0x1\n";
        File file = PatchSafety.exportPatch(work, patch);
        assertTrue(file.getName().endsWith(".jpatch"));

        PatchSafety.Patch read = PatchSafety.readPatch(file);
        assertEquals("bool", read.tool);
        assertEquals(patch.target, read.target);
        assertEquals(patch.arg, read.arg);
        assertEquals(patch.diff, read.diff);
    }

    @Test
    public void damagedPatchIsRejected() throws Exception {
        File file = File.createTempFile("juzoor-broken", ".jpatch");
        file.deleteOnExit();
        Files.write(file.toPath(), "tool=bool\n".getBytes(StandardCharsets.UTF_8));
        try {
            PatchSafety.readPatch(file);
            throw new AssertionError("a patch without a version must be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("version"));
        }
    }

    @Test
    public void dryRunParsesEveryDexInTheArchive() throws Exception {
        File work = Files.createTempDirectory("juzoor-dry").toFile();
        File apk = new File(work, "sample.apk");
        byte[] dex = Files.readAllBytes(new File("test/resources/sample.dex").toPath());
        try (ZipOutputStream zip = new ZipOutputStream(new java.io.FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(dex);
            zip.closeEntry();
        }
        String report = PatchSafety.dryRun(apk);
        assertTrue(report.contains("1 DEX file"));
        assertTrue(report.contains("class"));
    }

    @Test
    public void verifyDexRejectsGarbage() throws Exception {
        File work = Files.createTempDirectory("juzoor-verify").toFile();
        try {
            PatchSafety.verifyDex(new byte[256], work);
            throw new AssertionError("garbage must not pass the dry run");
        } catch (java.io.IOException expected) {
            assertNotNull(expected.getMessage());
            assertFalse(expected.getMessage().isEmpty());
        }
    }

    @Test
    public void safeNamesNeverEscapeTheFolder() {
        assertEquals("a_b_c.apk", PatchSafety.safeName("a/b:c.apk"));
        assertEquals("backup", PatchSafety.safeName("   "));
        assertFalse(PatchSafety.safeName("../x").contains("/"));
    }
}
