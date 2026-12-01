package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;

public class HexEditTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void parsesCommonHexNotations() {
        byte[] expected = {0x7f, 0x45, 0x4c, 0x46};
        assertArrayEquals(expected, HexEdit.parseHex("7f 45 4c 46"));
        assertArrayEquals(expected, HexEdit.parseHex("0x7F:0x45-0x4C0x46"));
        assertArrayEquals(expected, HexEdit.parseHex("7f454c46"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOddLength() {
        HexEdit.parseHex("abc");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonHex() {
        HexEdit.parseHex("zz");
    }

    @Test
    public void dumpsRequestedWindow() throws Exception {
        File file = tmp.newFile("data.bin");
        Files.write(file.toPath(), new byte[]{0x41, 0x42, 0x43, 0x44});
        String dump = HexEdit.dump(file, 1, 2);
        assertTrue(dump.contains("42 43"));
        assertTrue(dump.contains("|BC|"));
    }

    @Test
    public void findsPatternAcrossChunkBoundary() throws Exception {
        File file = tmp.newFile("large.bin");
        byte[] data = new byte[70_000];
        int at = 65_534;
        data[at] = 1;
        data[at + 1] = 2;
        data[at + 2] = 3;
        data[at + 3] = 4;
        Files.write(file.toPath(), data);
        long[] hits = HexEdit.find(file, new byte[]{1, 2, 3, 4}, 10);
        assertEquals(1, hits.length);
        assertEquals(at, hits[0]);
    }

    @Test
    public void patchCreatesBackupAndWritesBytes() throws Exception {
        File file = tmp.newFile("patch.bin");
        Files.write(file.toPath(), new byte[]{1, 2, 3, 4});
        HexEdit.patch(file, 1, new byte[]{9, 8});
        byte[] patched = Files.readAllBytes(file.toPath());
        assertArrayEquals(new byte[]{1, 9, 8, 4}, patched);
        File backup = new File(file.getParentFile(), file.getName() + ".bak");
        assertTrue(backup.isFile());
        byte[] original = Files.readAllBytes(backup.toPath());
        assertArrayEquals(new byte[]{1, 2, 3, 4}, original);

        HexEdit.patch(file, 0, new byte[]{7});
        assertArrayEquals(new byte[]{1, 2, 3, 4}, Files.readAllBytes(backup.toPath()));
    }

    @Test
    public void patchOutsideFileIsRejected() throws Exception {
        File file = tmp.newFile("short.bin");
        Files.write(file.toPath(), new byte[]{1, 2});
        try {
            HexEdit.patch(file, 1, new byte[]{1, 2, 3});
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("outside"));
            return;
        }
        throw new AssertionError("patch should have failed");
    }
}
