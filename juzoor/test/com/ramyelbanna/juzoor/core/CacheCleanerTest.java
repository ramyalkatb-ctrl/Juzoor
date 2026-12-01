package com.ramyelbanna.juzoor.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

public class CacheCleanerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void removesOnlyKnownTemporaryFolders() throws Exception {
        File cache = tmp.newFolder("cache");
        File work = new File(cache, "work");
        assertTrue(work.mkdirs());
        File a = new File(work, "classes.dex");
        java.nio.file.Files.write(a.toPath(), new byte[]{1, 2, 3, 4});
        File batch = new File(cache, "batch/0");
        assertTrue(batch.mkdirs());
        File b = new File(batch, "chunk.bin");
        java.nio.file.Files.write(b.toPath(), new byte[]{5, 6});
        File saved = new File(cache, "keep-me.txt");
        java.nio.file.Files.write(saved.toPath(), new byte[]{7});

        CacheCleaner.Result result = CacheCleaner.clear(cache);

        assertEquals(2, result.files);
        assertEquals(6L, result.bytes);
        assertFalse(work.exists());
        assertFalse(new File(cache, "batch").exists());
        assertTrue(saved.isFile());
        assertFalse(CacheCleaner.hasTemporaryData(cache));
    }

    @Test
    public void secondRunIsANoOp() throws Exception {
        File cache = tmp.newFolder("cache2");
        assertTrue(new File(cache, "incoming").mkdirs());
        CacheCleaner.clear(cache);
        CacheCleaner.Result again = CacheCleaner.clear(cache);
        assertEquals(0, again.files);
        assertEquals(0L, again.bytes);
    }

    @Test
    public void nullAndMissingCacheAreSafe() throws Exception {
        assertEquals(0, CacheCleaner.clear(null).files);
        assertEquals(0, CacheCleaner.clear(new File(tmp.getRoot(), "missing")).files);
        assertFalse(CacheCleaner.hasTemporaryData(null));
    }
}
