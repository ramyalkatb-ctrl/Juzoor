package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.ramyelbanna.juzoor.core.KeystoreUtil;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Juzoor 5.2.0 - offline launcher icon replacer.
 *
 * <p>The decoded manifest points at a resource id; the compiled resource table
 * maps that id to every density/config file.  Adaptive icons are XML files, so
 * the engine follows their {@code @0x...} drawable references and replaces the
 * actual bitmap layers instead of overwriting the XML.  The archive is then
 * rebuilt and signed with the bundled local key.</p>
 */
public final class ApkIconChanger {

    private static final Pattern ICON_REF =
            Pattern.compile("android:(?:round)?[Ii]con=\"@0x([0-9a-fA-F]+)\"");
    private static final Pattern ANY_REF =
            Pattern.compile("@0x([0-9a-fA-F]+)");

    public static final class Result {
        public boolean success;
        public String error = "";
        public File output;
        public int replaced;
        public String signature = "unsigned";
    }

    private ApkIconChanger() {
    }

    public static Result replace(Context ctx, File apk, File image) {
        Result result = new Result();
        try {
            if (apk == null || !apk.isFile()) throw new IllegalArgumentException("APK not found");
            if (image == null || !image.isFile()) throw new IllegalArgumentException("Image not found");

            Bitmap bitmap = decode(image);
            if (bitmap == null) throw new IllegalArgumentException("Unsupported image format");

            Set<String> targets = iconPaths(apk);
            if (targets.isEmpty()) {
                // Fallback: replace the mipmap launcher bitmaps by name. This
                // keeps the feature useful for archives whose manifest holds a
                // plain string reference instead of a resource id.
                targets = mipmapPaths(apk);
            }
            if (targets.isEmpty()) {
                throw new IllegalStateException("No launcher icon bitmap found in this APK");
            }

            byte[] png = png(bitmap);
            Repackager.Options options = new Repackager.Options();
            options.v1 = Prefs.signV1();
            options.v2 = Prefs.signV2();
            options.v3 = Prefs.signV3();
            options.minSdk = 26;
            options.keystore = KeystoreUtil.defaultKeystore(ctx);
            options.storePass = KeystoreUtil.PASSWORD;
            options.keyPass = KeystoreUtil.PASSWORD;
            options.alias = KeystoreUtil.ALIAS;
            for (String path : targets) {
                options.replacements.put(path, png);
            }

            File base = ctx.getExternalFilesDir(null);
            if (base == null) base = ctx.getFilesDir();
            File dir = new File(base, "free");
            if (!dir.exists()) dir.mkdirs();
            File output = new File(dir, "icon-" + System.currentTimeMillis() + ".apk");
            Repackager.Result repack = Repackager.run(apk, output, options, null);
            if (!repack.success) throw new IllegalStateException(repack.error);

            result.output = output;
            result.replaced = repack.filesPatched;
            result.signature = repack.signature;
            result.success = true;
            LogManager.s("FreeTools: launcher icon replaced in " + apk.getName()
                    + " -> " + output.getName() + " (" + result.replaced + " files)");
        } catch (Throwable t) {
            result.error = String.valueOf(t.getMessage() == null ? t : t.getMessage());
            LogManager.e("FreeTools: icon changer failed: " + t);
        }
        return result;
    }

    private static Bitmap decode(File image) {
        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(image.getAbsolutePath(), probe);
        if (probe.outWidth <= 0 || probe.outHeight <= 0) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        int scale = 1;
        while (probe.outWidth / (scale * 2) > 2048 || probe.outHeight / (scale * 2) > 2048) {
            scale *= 2;
        }
        opts.inSampleSize = scale;
        Bitmap source = BitmapFactory.decodeFile(image.getAbsolutePath(), opts);
        if (source == null) return null;

        // Centre-crop to a square, then scale to a launcher-friendly 512 px.
        int side = Math.min(source.getWidth(), source.getHeight());
        int left = (source.getWidth() - side) / 2;
        int top = (source.getHeight() - side) / 2;
        Bitmap square = Bitmap.createBitmap(source, left, top, side, side);
        Bitmap scaled = Bitmap.createScaledBitmap(square, 512, 512, true);
        if (scaled != square) square.recycle();
        if (scaled != source) source.recycle();
        return scaled;
    }

    private static byte[] png(Bitmap bitmap) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        return out.toByteArray();
    }

    private static Set<String> iconPaths(File apk) throws Exception {
        Set<String> paths = new LinkedHashSet<>();
        ZipFile zip = new ZipFile(apk);
        try {
            byte[] manifest = read(zip, "AndroidManifest.xml", 4 * 1024 * 1024);
            if (manifest == null) return paths;
            String xml = BinaryXml.decode(manifest);
            Matcher matcher = ICON_REF.matcher(xml);
            ResourceTable table = resourceTable(zip);
            while (matcher.find()) {
                int id = Integer.parseInt(matcher.group(1), 16);
                collect(zip, table, id, paths, 0);
            }
        } finally {
            zip.close();
        }
        return paths;
    }

    private static void collect(ZipFile zip, ResourceTable table, int id,
                                Set<String> paths, int depth) throws Exception {
        if (table == null || depth > 3) return;
        for (String path : table.sourcePathsForId(id)) {
            if (!path.endsWith(".xml")) {
                if (isBitmap(path)) paths.add(path);
                continue;
            }
            byte[] data = read(zip, path, 4 * 1024 * 1024);
            if (data == null) continue;
            Matcher refs = ANY_REF.matcher(BinaryXml.decode(data));
            while (refs.find()) {
                int child = Integer.parseInt(refs.group(1), 16);
                collect(zip, table, child, paths, depth + 1);
            }
        }
    }

    private static ResourceTable resourceTable(ZipFile zip) {
        try {
            byte[] arsc = read(zip, "resources.arsc", 64 * 1024 * 1024);
            if (arsc == null) return null;
            ResourceTable table = new ResourceTable(arsc);
            table.parse();
            return table;
        } catch (Throwable t) {
            LogManager.w("FreeTools: resource table unavailable for icon lookup: " + t);
            return null;
        }
    }

    private static Set<String> mipmapPaths(File apk) throws Exception {
        Set<String> paths = new LinkedHashSet<>();
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith("res/mipmap")) continue;
                String lower = name.toLowerCase(java.util.Locale.US);
                if (!lower.endsWith(".png") && !lower.endsWith(".webp")) continue;
                if (lower.contains("ic_launcher")) paths.add(name);
            }
        } finally {
            zip.close();
        }
        return paths;
    }

    private static boolean isBitmap(String path) {
        String lower = path.toLowerCase(java.util.Locale.US);
        return lower.endsWith(".png") || lower.endsWith(".webp")
                || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    private static byte[] read(ZipFile zip, String name, int limit) throws Exception {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return null;
        java.io.InputStream in = zip.getInputStream(entry);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int total = 0;
            int n;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                total += n;
                if (total >= limit) break;
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
