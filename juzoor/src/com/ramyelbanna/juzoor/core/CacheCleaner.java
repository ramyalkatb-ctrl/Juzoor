package com.ramyelbanna.juzoor.core;

import java.io.File;

/**
 * Juzoor 4.7.0 - removes the temporary directories created by unpacking,
 * batch jobs, the DEX chunker and the share provider.
 *
 * <p>Only known temporary folders are touched.  Recovered projects, exported
 * ZIP files, logs and the premium output directory live outside the cache and
 * are never deleted.  The routine is a plain {@link File} operation so it can
 * be unit tested without an Android device.</p>
 */
public final class CacheCleaner {

    /** Cache subdirectories owned by the analysis pipeline. */
    public static final String[] TEMP_DIRS = {
            "work", "incoming", "incoming-batch", "batch", "jadx-chunks", "security"
    };

    public static final class Result {
        public int files;
        public long bytes;
        /** True when a conversion or batch prevented the cleanup. */
        public boolean skipped;

        public String line() {
            return files + " file(s), " + bytes + " byte(s)";
        }
    }

    private CacheCleaner() {
    }

    /**
     * Deletes the known temporary folders below {@code cacheDir}.
     *
     * @return the number of files and bytes that existed before deletion
     */
    public static Result clear(File cacheDir) {
        Result result = new Result();
        if (cacheDir == null || !cacheDir.isDirectory()) return result;
        for (String name : TEMP_DIRS) {
            File child = new File(cacheDir, name);
            if (!child.exists()) continue;
            measure(child, result);
            delete(child);
        }
        return result;
    }

    /** True when at least one temporary folder currently exists. */
    public static boolean hasTemporaryData(File cacheDir) {
        if (cacheDir == null || !cacheDir.isDirectory()) return false;
        for (String name : TEMP_DIRS) {
            if (new File(cacheDir, name).exists()) return true;
        }
        return false;
    }

    private static void measure(File file, Result result) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) measure(child, result);
            }
            return;
        }
        result.files++;
        result.bytes += Math.max(0L, file.length());
    }

    private static void delete(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) delete(child);
            }
        }
        // A failed delete is not fatal: the cache may contain a file that a
        // share target is still reading. It will be retried on the next run.
        file.delete();
    }
}
