package com.ramyelbanna.juzoor.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Juzoor 4.3.0 - self unpack protection.
 *
 * Detects when the user tries to unpack Juzoor itself with Juzoor.
 * If the package name of the target archive matches our own package the
 * caller must show the protection screen and close the application.
 */
public final class SelfGuard {

    public static final String PACKAGE = "com.ramyelbanna.juzoor";

    private static final String[] ARCHIVE_EXT = {
            ".apk", ".aab", ".xapk", ".apk+", ".apks", ".zip"
    };

    private SelfGuard() {
    }

    /** @return true when the given file is Juzoor itself. */
    public static boolean isSelf(File file) {
        if (file == null || !file.isFile()) return false;
        String lower = file.getName().toLowerCase();
        boolean archive = false;
        for (String ext : ARCHIVE_EXT) {
            if (lower.endsWith(ext)) {
                archive = true;
                break;
            }
        }
        if (!archive) return false;

        // Fast path: filename mentions juzoor and it is an installable archive.
        if (lower.contains("juzoor") && !lower.endsWith(".zip")) return true;

        // Reliable path: inspect the binary AndroidManifest.xml inside the archive.
        try {
            return archiveDeclaresSelf(file);
        } catch (Throwable t) {
            LogManager.w("SelfGuard: could not inspect " + file.getName() + " (" + t + ")");
            return false;
        }
    }

    private static boolean archiveDeclaresSelf(File file) throws Exception {
        ZipFile zip = null;
        try {
            zip = new ZipFile(file);
            ZipEntry entry = zip.getEntry("AndroidManifest.xml");
            if (entry == null) entry = zip.getEntry("base/manifest/AndroidManifest.xml");
            if (entry == null) return false;
            InputStream in = zip.getInputStream(entry);
            byte[] head = readHead(in, 96 * 1024);
            if (head == null || head.length == 0) return false;
            byte[] utf8 = PACKAGE.getBytes(StandardCharsets.UTF_8);
            byte[] utf16 = PACKAGE.getBytes(StandardCharsets.UTF_16LE);
            return indexOf(head, utf8) >= 0 || indexOf(head, utf16) >= 0;
        } finally {
            if (zip != null) {
                try {
                    zip.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static byte[] readHead(InputStream in, int max) throws Exception {
        try {
            byte[] buffer = new byte[max];
            int read = 0;
            while (read < max) {
                int n = in.read(buffer, read, max - read);
                if (n <= 0) break;
                read += n;
            }
            if (read <= 0) return new byte[0];
            byte[] out = new byte[read];
            System.arraycopy(buffer, 0, out, 0, read);
            return out;
        } finally {
            try {
                in.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        if (needle.length == 0 || haystack.length < needle.length) return -1;
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    /** Convenience overload used by the conversion pipeline. */
    public static boolean isSelf(String path) {
        if (path == null) return false;
        return isSelf(new File(path));
    }

    /** Kept for symmetry with older call sites. */
    public static boolean isSelfArchive(File file) {
        return isSelf(file);
    }

    /** Unused helper retained for debugging archive detection. */
    static boolean isZip(File file) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            int a = in.read();
            int b = in.read();
            return a == 'P' && b == 'K';
        } catch (Throwable t) {
            return false;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
