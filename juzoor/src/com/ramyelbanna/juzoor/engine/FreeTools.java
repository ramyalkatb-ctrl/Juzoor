package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Locale;

/**
 * Juzoor 4.5.0 - the six tools available to Trial users.
 *
 * <p>Every routine is local and read-only.  The hex viewer is hard capped at
 * 1 MB so a Trial device can never be used to dump a whole binary; the hash
 * calculator, APK inspector, log search, image viewer and theme switcher have
 * no artificial limits.</p>
 */
public final class FreeTools {

    /** Trial hex viewer hard cap: 1 MB. */
    public static final int HEX_LIMIT = 1024 * 1024;

    private FreeTools() {
    }

    // ------------------------------------------------------------ hex viewer

    public static String hex(File file) {
        StringBuilder sb = new StringBuilder(1 << 14);
        byte[] data = StringExtractor.read(file, HEX_LIMIT);
        sb.append("HEX ").append(file.getName()).append("  ")
                .append(data.length).append(" / ").append(file.length()).append(" bytes");
        if (file.length() > HEX_LIMIT) {
            sb.append("  (Trial limit 1 MB)");
        }
        sb.append("\n\n");
        for (int off = 0; off < data.length; off += 16) {
            sb.append(String.format(Locale.US, "%08x  ", off));
            for (int i = 0; i < 16; i++) {
                if (off + i < data.length) {
                    sb.append(String.format(Locale.US, "%02x ", data[off + i] & 0xFF));
                } else {
                    sb.append("   ");
                }
                if (i == 7) sb.append(' ');
            }
            sb.append(" |");
            for (int i = 0; i < 16 && off + i < data.length; i++) {
                int c = data[off + i] & 0xFF;
                sb.append(c >= 0x20 && c < 0x7F ? (char) c : '.');
            }
            sb.append("|\n");
        }
        LogManager.i("FreeTools: hex view " + file.getName() + " (" + data.length + " bytes)");
        return sb.toString();
    }

    // ---------------------------------------------------------------- hashes

    public static String hashes(File file) {
        StringBuilder sb = new StringBuilder();
        sb.append("HASH ").append(file.getName()).append("  ").append(file.length()).append(" bytes\n\n");
        String[] algos = {"MD5", "SHA-1", "SHA-256"};
        for (String algo : algos) {
            sb.append(algo).append(": ").append(digest(algo, file)).append('\n');
        }
        LogManager.i("FreeTools: hashes " + file.getName());
        return sb.toString();
    }

    private static String digest(String algo, File file) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance(algo);
            byte[] data = ZipUtil.readFile(file);
            byte[] out = md.digest(data);
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return "error: " + e.getMessage();
        }
    }

    // ------------------------------------------------------------ apk info

    public static String apkInfo(Context ctx, File apk) {
        StringBuilder sb = new StringBuilder();
        PackageManager pm = ctx.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES
                        | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS);
        if (info == null) {
            sb.append("APK INFO\n\nnot a readable APK: ").append(apk.getName());
            return sb.toString();
        }
        ApplicationInfo ai = info.applicationInfo;
        sb.append("APK INFO\n\n");
        sb.append("file:        ").append(apk.getName()).append('\n');
        sb.append("size:        ").append(apk.length()).append(" bytes\n");
        sb.append("package:     ").append(info.packageName).append('\n');
        sb.append("version:     ").append(info.versionName).append(" (").append(info.versionCode).append(")\n");
        if (ai != null) {
            sb.append("label:       ").append(ai.loadLabel(pm)).append('\n');
            sb.append("minSdk:      ").append(ai.minSdkVersion).append('\n');
            sb.append("targetSdk:   ").append(ai.targetSdkVersion).append('\n');
            sb.append("debuggable:  ").append((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0).append('\n');
        }
        sb.append("activities:  ").append(info.activities == null ? 0 : info.activities.length).append('\n');
        sb.append("services:    ").append(info.services == null ? 0 : info.services.length).append('\n');
        sb.append("receivers:   ").append(info.receivers == null ? 0 : info.receivers.length).append('\n');
        sb.append("\npermissions (").append(info.requestedPermissions == null ? 0
                : info.requestedPermissions.length).append("):\n");
        if (info.requestedPermissions != null) {
            for (String p : info.requestedPermissions) sb.append("  ").append(p).append('\n');
        }
        if (ai != null) {
            try {
                Drawable icon = ai.loadIcon(pm);
                if (icon != null) {
                    File dir = new File(ctx.getFilesDir(), "free");
                    dir.mkdirs();
                    File out = new File(dir, "icon-" + info.packageName + ".png");
                    Bitmap bmp = drawableBitmap(icon);
                    if (bmp != null) {
                        FileOutputStream fos = new FileOutputStream(out);
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                        fos.close();
                        sb.append("\nicon saved: ").append(out.getAbsolutePath()).append('\n');
                    }
                }
            } catch (Throwable ignored) {
                // icon extraction is best effort
            }
        }
        LogManager.i("FreeTools: apk info " + info.packageName);
        return sb.toString();
    }

    private static Bitmap drawableBitmap(Drawable d) {
        int w = Math.max(1, d.getIntrinsicWidth());
        int h = Math.max(1, d.getIntrinsicHeight());
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return bmp;
    }

    // ------------------------------------------------------------ log search

    public static String searchLogs(String query) {
        StringBuilder sb = new StringBuilder();
        List<LogManager.Entry> all = LogManager.all();
        int hits = 0;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        for (LogManager.Entry e : all) {
            String line = "[" + e.level + "] " + e.message;
            if (q.isEmpty() || line.toLowerCase(Locale.US).contains(q)) {
                sb.append(line).append('\n');
                hits++;
                if (hits >= 500) break;
            }
        }
        LogManager.i("FreeTools: log search '" + query + "' -> " + hits + " hits");
        return hits == 0 ? "No log entries matched: " + query : sb.toString();
    }

    // ----------------------------------------------------------- image viewer

    public static String imageInfo(File file) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), o);
        StringBuilder sb = new StringBuilder();
        sb.append("IMAGE ").append(file.getName()).append('\n');
        sb.append("size:   ").append(file.length()).append(" bytes\n");
        sb.append("width:  ").append(o.outWidth).append('\n');
        sb.append("height: ").append(o.outHeight).append('\n');
        sb.append("format: ").append(o.outMimeType == null ? "unknown" : o.outMimeType).append('\n');
        LogManager.i("FreeTools: image " + file.getName() + " " + o.outWidth + "x" + o.outHeight);
        return sb.toString();
    }

    // ---------------------------------------------------------- theme switch

    public static String toggleTheme(Context ctx) {
        boolean dark = Prefs.dark();
        Prefs.setDark(!dark);
        String mode = !dark ? "dark" : "light";
        LogManager.i("FreeTools: theme switched to " + mode);
        return "Theme: " + mode;
    }
}
