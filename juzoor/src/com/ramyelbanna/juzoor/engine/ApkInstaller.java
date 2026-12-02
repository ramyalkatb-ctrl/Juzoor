package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import com.ramyelbanna.juzoor.InstallResultReceiver;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * Juzoor 5.9.0 - two real installation paths for a patched or cloned APK.
 *
 * <ol>
 *   <li><b>Root</b>: {@code pm install} / {@code pm install-create} over
 *       {@code su}.  This is the only way to install silently, and the only
 *       way to run the "replace and keep data" transaction (uninstall with
 *       {@code -k}, install the new signature, roll the original back if the
 *       install fails).</li>
 *   <li><b>Session</b>: the official {@link PackageInstaller} API.  It shows
 *       Android's own confirmation sheet, supports multi-APK split sets and
 *       works without root.</li>
 * </ol>
 *
 * <p>Root detection is only a capability check ({@code su -c id}); it is
 * never a security block, in line with Juzoor's root-friendly design.</p>
 */
public final class ApkInstaller {

    public static final int MODE_SIDE_BY_SIDE = 0;
    public static final int MODE_REPLACE_KEEP_DATA = 1;
    public static final int MODE_UPDATE = 2;

    /** Called on the main thread when Android reports the session result. */
    public interface ResultListener {
        void onInstallResult(boolean success, String message);
    }

    /** Raised before a session when the user must allow unknown app sources. */
    public static final class PermissionRequired extends IOException {
        public PermissionRequired(String message) {
            super(message);
        }
    }

    private static final List<ResultListener> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile boolean rootChecked;
    private static volatile boolean rootAvailable;
    private static volatile long rootCheckedAt;
    private static volatile boolean lastResultSuccess;
    private static volatile String lastResultMessage = "";
    private static volatile long lastResultAt;

    private ApkInstaller() {
    }

    public static void addListener(ResultListener listener) {
        if (listener != null && !LISTENERS.contains(listener)) LISTENERS.add(listener);
    }

    public static void removeListener(ResultListener listener) {
        LISTENERS.remove(listener);
    }

    /** Result callback from {@link InstallResultReceiver}. */
    public static void deliver(int status, String message) {
        boolean success = status == PackageInstaller.STATUS_SUCCESS;
        lastResultSuccess = success;
        lastResultMessage = message == null ? "" : message;
        lastResultAt = LISTENERS.isEmpty() ? System.currentTimeMillis() : 0;
        for (ResultListener listener : LISTENERS) {
            try {
                listener.onInstallResult(success, message == null ? "" : message);
            } catch (Throwable ignored) {
                // A closing Activity must not break the result broadcast.
            }
        }
        if (success) {
            Log.i("ApkInstaller", "Install session succeeded");
            LogManager.s("Install session succeeded");
        } else {
            Log.w("ApkInstaller", "Install session failed: " + message);
            LogManager.e("Install session failed: " + message);
        }
    }

    /** Returns and clears a result delivered while no screen was listening. */
    public static String takeResultMessage() {
        if (lastResultAt == 0 || System.currentTimeMillis() - lastResultAt > 60000L) {
            return null;
        }
        lastResultAt = 0;
        return lastResultSuccess ? "ok:" + lastResultMessage
                : "fail:" + lastResultMessage;
    }

    /* ------------------------------------------------------------------ */
    /* Capability checks                                                   */
    /* ------------------------------------------------------------------ */

    /**
     * Cheap, prompt-free check used by the analysis screen. It only looks for
     * common root binaries/markers; the real {@link #isRootAvailable()} check
     * runs when the user actually requests a root install.
     */
    public static boolean isRootProbablyAvailable() {
        String[] markers = {"/system/bin/su", "/system/xbin/su", "/sbin/su",
                "/su/bin/su", "/data/adb/magisk", "/data/adb/ksu", "/data/adb/modules"};
        for (String marker : markers) {
            try {
                if (new File(marker).exists()) return true;
            } catch (Throwable ignored) {
                // A denied path is simply not a marker.
            }
        }
        return false;
    }

    public static boolean isRootAvailable() {
        long now = System.currentTimeMillis();
        if (rootChecked && now - rootCheckedAt < 30000L) return rootAvailable;
        rootChecked = true;
        rootCheckedAt = now;
        rootAvailable = checkRoot();
        Log.i("ApkInstaller", "Root available: " + rootAvailable);
        return rootAvailable;
    }

    private static boolean checkRoot() {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", "id")
                    .redirectErrorStream(true).start();
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroy();
                return false;
            }
            String output = readText(process.getInputStream()).trim();
            return process.exitValue() == 0 && output.contains("uid=0");
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (process != null && process.isAlive()) process.destroy();
        }
    }

    public static boolean hasInstallPermission(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true;
        try {
            return ctx.getPackageManager().canRequestPackageInstalls();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Intent unknownSourcesIntent(Context ctx) {
        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + ctx.getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    /* ------------------------------------------------------------------ */
    /* Public install entry point                                          */
    /* ------------------------------------------------------------------ */

    public static void install(Context ctx, List<File> apks, int mode,
                               String packageName, File rollback, LogSink log)
            throws Exception {
        if (ctx == null) throw new IOException("No context");
        List<File> files = new ArrayList<>();
        if (apks != null) {
            for (File apk : apks) {
                if (apk != null && apk.isFile()) files.add(apk);
            }
        }
        if (files.isEmpty()) throw new IOException("No signed APK to install");
        boolean root = isRootAvailable();
        if (mode == MODE_REPLACE_KEEP_DATA) {
            if (!root) {
                throw new IOException("Root is required to replace an app and keep its data");
            }
            if (packageName == null || packageName.isEmpty()) {
                throw new IOException("The package name is unknown");
            }
            log(log, "Root install: replacing " + packageName + " with data kept");
            rootInstall(ctx, files, packageName, true, rollback, log);
            return;
        }
        if (root && Prefs.rootInstall()) {
            log(log, "Root install: " + files.size() + " APK(s)");
            rootInstall(ctx, files, packageName, false, rollback, log);
            return;
        }
        log(log, "PackageInstaller session: " + files.size() + " APK(s)");
        sessionInstall(ctx, files, packageName);
    }

    private static void log(LogSink log, String message) {
        if (log != null) log.log(LogManager.INFO, message);
        Log.i("ApkInstaller", message);
    }

    /* ------------------------------------------------------------------ */
    /* Official session installer                                          */
    /* ------------------------------------------------------------------ */

    private static void sessionInstall(Context ctx, List<File> files, String packageName)
            throws IOException {
        if (!hasInstallPermission(ctx)) {
            throw new PermissionRequired("Allow Juzoor to install unknown apps first");
        }
        PackageManager pm = ctx.getPackageManager();
        PackageInstaller installer = pm.getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (packageName != null && !packageName.isEmpty()) {
            params.setAppPackageName(packageName);
        }
        long total = 0;
        for (File file : files) total += file.length();
        params.setSize(total);
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(sessionId);
        try {
            int index = 0;
            for (File file : files) {
                String name = index == 0 ? "base.apk" : "split-" + index + ".apk";
                OutputStream out = session.openWrite(name, 0, file.length());
                InputStream in = new FileInputStream(file);
                try {
                    byte[] buffer = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                    session.fsync(out);
                } finally {
                    in.close();
                    out.close();
                }
                index++;
            }
            Intent result = new Intent(ctx, InstallResultReceiver.class);
            result.setAction(InstallResultReceiver.ACTION_INSTALL_RESULT);
            int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags |= android.app.PendingIntent.FLAG_MUTABLE;
            }
            android.app.PendingIntent pending = android.app.PendingIntent.getBroadcast(
                    ctx, sessionId, result, flags);
            session.commit(pending.getIntentSender());
        } catch (Throwable t) {
            session.abandon();
            if (t instanceof IOException) throw (IOException) t;
            throw new IOException("Install session failed: " + t);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Root installer                                                      */
    /* ------------------------------------------------------------------ */

    private static void rootInstall(Context ctx, List<File> files, String packageName,
                                    boolean keepData, File rollback, LogSink log)
            throws IOException {
        String stamp = String.valueOf(System.currentTimeMillis());
        String dir = "/data/local/tmp/juzoor-install-" + stamp;
        StringBuilder script = new StringBuilder();
        script.append("set -e\n");
        script.append("DIR=").append(quote(dir)).append('\n');
        script.append("mkdir -p \"$DIR\"\n");
        long total = 0;
        List<String> names = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            File file = files.get(i);
            total += file.length();
            String name = i == 0 ? "base.apk" : "split-" + i + ".apk";
            names.add(name);
            script.append("cp ").append(quote(file.getAbsolutePath()))
                    .append(" \"$DIR/").append(name).append("\"\n");
        }
        if (keepData) {
            script.append("pm uninstall -k --user 0 ").append(quote(packageName))
                    .append(" >/dev/null 2>&1 || true\n");
        }
        if (files.size() == 1) {
            script.append("OUT=$(pm install -r -d \"$DIR/base.apk\" 2>&1) || true\n");
        } else {
            script.append("OUT=$(pm install-create -r -d -S ").append(total)
                    .append(" 2>&1) || true\n");
            script.append("echo \"$OUT\"\n");
            script.append("SID=$(echo \"$OUT\" | sed -n 's/.*\\[\\([0-9][0-9]*\\)\\].*/\\1/p')\n");
            script.append("[ -n \"$SID\" ] || { echo 'INSTALL_FAILED: no session'; exit 1; }\n");
            for (int i = 0; i < names.size(); i++) {
                File file = files.get(i);
                script.append("pm install-write -S ").append(file.length())
                        .append(" $SID ").append(names.get(i))
                        .append(" \"$DIR/").append(names.get(i)).append("\" || true\n");
            }
            script.append("OUT=$(pm install-commit $SID 2>&1) || true\n");
        }
        script.append("echo \"$OUT\"\n");
        script.append("case \"$OUT\" in *Success*) OK=1 ;; *) OK=0 ;; esac\n");
        script.append("if [ \"$OK\" != \"1\" ]; then\n");
        if (rollback != null && rollback.isFile()) {
            script.append("  cp ").append(quote(rollback.getAbsolutePath()))
                    .append(" \"$DIR/rollback.apk\"\n");
            script.append("  pm install -r -d \"$DIR/rollback.apk\" >/dev/null 2>&1 || true\n");
        }
        script.append("  rm -rf \"$DIR\"\n  exit 1\nfi\n");
        script.append("rm -rf \"$DIR\"\n");
        script.append("exit 0\n");

        String output = runRoot(script.toString());
        if (!output.toLowerCase(Locale.US).contains("success")) {
            throw new IOException("Root install failed: " + concise(output));
        }
        log(log, "Root install succeeded");
    }

    private static String runRoot(String script) throws IOException {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", script)
                    .redirectErrorStream(true).start();
            if (!process.waitFor(180, TimeUnit.SECONDS)) {
                process.destroy();
                throw new IOException("Root install timed out");
            }
            String output = readText(process.getInputStream());
            if (process.exitValue() != 0) {
                throw new IOException("su exited with " + process.exitValue()
                        + ": " + concise(output));
            }
            return output;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Root install interrupted", interrupted);
        } finally {
            if (process != null && process.isAlive()) process.destroy();
        }
    }

    private static String concise(String value) {
        if (value == null) return "";
        String text = value.trim().replace('\n', ' ');
        return text.length() > 400 ? text.substring(0, 400) + "…" : text;
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static String readText(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}
