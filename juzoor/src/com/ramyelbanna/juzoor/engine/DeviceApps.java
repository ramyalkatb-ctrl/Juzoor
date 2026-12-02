package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import com.ramyelbanna.juzoor.R;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Juzoor 5.7.0 - installed-application scanner.
 *
 * <p>The "My Device" tab lists every launchable package through the public
 * {@link PackageManager}; no root is required. Selecting a row can copy the
 * base APK and every split to Juzoor's private device folder, then hand the
 * base file to the modding suite or the full conversion pipeline.</p>
 */
public final class DeviceApps {

    /** One installed package, ready for the RecyclerView. */
    public static final class App {
        public final String packageName;
        public final String label;
        public final String versionName;
        public final long versionCode;
        public final boolean system;
        public final String sourceDir;
        public final String[] splitSourceDirs;

        App(String packageName, String label, String versionName, long versionCode,
            boolean system, String sourceDir, String[] splitSourceDirs) {
            this.packageName = packageName;
            this.label = label;
            this.versionName = versionName;
            this.versionCode = versionCode;
            this.system = system;
            this.sourceDir = sourceDir;
            this.splitSourceDirs = splitSourceDirs == null ? new String[0] : splitSourceDirs;
        }

        public String subtitle() {
            return packageName + " · " + versionName + " (" + versionCode + ")";
        }
    }

    private DeviceApps() {
    }

    /** All installed packages, alphabetically by label. */
    public static List<App> load(Context context, boolean includeSystem) {
        List<App> out = new ArrayList<>();
        if (context == null) return out;
        PackageManager pm = context.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        for (ApplicationInfo info : apps) {
            if (info == null || info.packageName == null) continue;
            boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (system && !includeSystem) continue;
            try {
                PackageInfo pkg = pm.getPackageInfo(info.packageName, 0);
                String label = String.valueOf(info.loadLabel(pm));
                String versionName = pkg.versionName == null ? "" : pkg.versionName;
                long versionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                        ? pkg.getLongVersionCode() : pkg.versionCode;
                out.add(new App(info.packageName, label, versionName, versionCode,
                        system, info.sourceDir, info.splitSourceDirs));
            } catch (Throwable ignored) {
                // A package can disappear while the list is being built.
            }
        }
        Collections.sort(out, new Comparator<App>() {
            @Override
            public int compare(App a, App b) {
                int byLabel = a.label.compareToIgnoreCase(b.label);
                return byLabel != 0 ? byLabel : a.packageName.compareTo(b.packageName);
            }
        });
        return out;
    }

    /**
     * Copies the base APK and all split APKs into
     * {@code files/device-apks/<package>/}. Returns the base file.
     */
    public static File extract(Context context, App app) throws IOException {
        if (app == null || app.sourceDir == null) throw new IOException("App has no APK");
        File dir = new File(ModdingToolkit.outDir(context, null),
                "device-apks/" + PatchSafety.safeName(app.packageName));
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        File base = new File(dir, PatchSafety.safeName(app.packageName) + "-base.apk");
        copy(new File(app.sourceDir), base);
        for (int i = 0; i < app.splitSourceDirs.length; i++) {
            File split = new File(app.splitSourceDirs[i]);
            if (!split.isFile()) continue;
            String name = split.getName();
            if (name == null || name.isEmpty()) name = "split-" + i + ".apk";
            copy(split, new File(dir, PatchSafety.safeName(name)));
        }
        return base;
    }

    /** Localized list of the files written by {@link #extract}. */
    public static String extractReport(Context context, App app, File base) {
        StringBuilder sb = new StringBuilder();
        sb.append(context.getString(R.string.device_report_title)).append("\n\n");
        sb.append(context.getString(R.string.device_report_app, app.label)).append('\n');
        sb.append(context.getString(R.string.device_report_package, app.packageName)).append('\n');
        sb.append(context.getString(R.string.device_report_version,
                app.versionName, app.versionCode)).append('\n');
        sb.append(context.getString(R.string.device_report_base,
                base.getAbsolutePath())).append('\n');
        File[] files = base.getParentFile() == null ? null : base.getParentFile().listFiles();
        int splits = 0;
        if (files != null) {
            for (File file : files) {
                if (file.equals(base) || !file.getName().toLowerCase(Locale.US).endsWith(".apk")) {
                    continue;
                }
                splits++;
                sb.append(context.getString(R.string.device_report_split,
                        file.getAbsolutePath())).append('\n');
            }
        }
        sb.append('\n').append(context.getString(R.string.device_report_splits, splits));
        return sb.toString();
    }

    private static void copy(File from, File to) throws IOException {
        File parent = to.getParentFile();
        if (parent != null) parent.mkdirs();
        FileInputStream in = new FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to);
        try {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        } finally {
            in.close();
            out.close();
        }
    }
}
