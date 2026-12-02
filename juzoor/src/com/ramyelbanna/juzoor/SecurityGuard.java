package com.ramyelbanna.juzoor;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Debug;
import android.util.Log;

import com.ramyelbanna.juzoor.core.CertificatePin;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Offline anti-tampering checks for Juzoor itself.
 *
 * <p>4.5.0 widens the guard from a simple debugger check to a local
 * instrumentation audit: Frida, Xposed/LSPosed, a live debugger, an emulator,
 * and finally the APK's own signing certificate pinned against the official
 * release hash.  Root (Magisk / KernelSU / SuperSU) is deliberately NOT a
 * threat: 4.6.0 detects it, logs an informational line to Logcat and keeps
 * running, because a reversing suite must work on rooted and unrooted devices.
 * The "Root environment diagnostics" setting only controls that Logcat line;
 * root is never mirrored to the Live Canvas and is never required.  Every
 * signal is gathered on-device; nothing is uploaded.  A positive result is
 * reported to the platform log as
 * {@code Log.e("Security", "Tamper detected: ...")}, written to the Juzoor log
 * directory, and the caller shows the black {@link SecurityWarningActivity}
 * screen.</p>
 */
public final class SecurityGuard {

    /** Tag required by the 4.5.0 specification. */
    public static final String TAG = "Security";

    /** SHA-256 of the official Juzoor release signing certificate. */
    private static final String EXPECTED_CERT_SHA256 =
            "0569bd7eae9996023b5b373e0a314b96ac1fb402eba64b3a03ca100d88e44c41";

    private static final String[] FRIDA_MARKERS = {
            "frida", "gum-js-loop", "gum", "gadget", "linjector", "frida-agent",
            "frida-server", "libfrida"
    };

    private static final String[] XPOSED_MARKERS = {
            "xposed", "lsposed", "edxp", "substrate", "riru", "zygisk"
    };

    private static final String[] ROOT_MARKERS = {
            "magisk", "supersu", "superuser", "busybox", "ksu", "kernelsu"
    };

    private static final String[] EMULATOR_MARKERS = {
            "goldfish", "ranchu", "vbox86", "genymotion", "google_sdk", "sdk_gphone",
            "emulator", "qemu"
    };

    /** Well-known Frida default port, hex encoded as it appears in /proc/net/tcp. */
    private static final String FRIDA_PORT_HEX = "69A2";

    /** Root is informational only; log it once per process, never in the UI. */
    private static boolean rootLogged;

    private SecurityGuard() {
    }

    /**
     * Returns a machine-readable reason code when the current process looks
     * tampered with, or {@code null} when everything is clean.
     */
    public static String inspect(Context context) {
        // 5.0.0 - debug builds must be testable even when signed with a local
        // key. BuildConfig.DEBUG is compiled from the actual build type, so a
        // release APK can never inherit this bypass. Release signature pinning
        // stays strict below.
        if (BuildConfig.DEBUG) {
            Log.w(TAG, "Debug build: Security bypassed for testing");
            LogManager.w("Debug build: Security bypassed for testing");
            return null;
        }

        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            return "debugger";
        }

        String maps = readText(new File("/proc/self/maps"));
        if (maps != null) {
            String lower = maps.toLowerCase(Locale.US);
            for (String marker : FRIDA_MARKERS) {
                if (lower.contains(marker)) return "frida";
            }
            for (String marker : XPOSED_MARKERS) {
                if (lower.contains(marker)) return "xposed";
            }
        }

        // A Frida server listening on its default port.
        String tcp = readText(new File("/proc/net/tcp"));
        if (tcp != null && tcp.toUpperCase(Locale.US).contains(FRIDA_PORT_HEX)) {
            return "frida";
        }

        // Xposed exposes a bridge class in every hooked process.
        try {
            Class.forName("de.robv.android.xposed.XposedBridge", false,
                    SecurityGuard.class.getClassLoader());
            return "xposed";
        } catch (Throwable ignored) {
        }

        // 4.6.0 — root is never a threat.  Juzoor is a reversing tool and must
        // run on rooted devices; detection is diagnostic only and is silenced
        // when the user turns off "Root environment diagnostics".
        if (Prefs.allowRoot()) {
            boolean rooted = hasRootEnvironment(maps);
            if (rooted && !rootLogged) {
                rootLogged = true;
                // 5.7.1 - keep this in Logcat only.  Showing a root line in
                // the Live Canvas made the app look like it was complaining
                // about (or requiring) root, while the normal pipeline works
                // on both rooted and unrooted devices.
                Log.i(TAG, "Root environment detected and allowed; root is optional");
            }
        }

        if (isEmulator()) return "emulator";

        // Signature pinning runs last: it is the most expensive check.
        // 5.1.0 - release builds compile the SHA-256 of the automatically
        // generated signing certificate into BuildConfig. When that pin is
        // present it is authoritative; older builds without a signing
        // property keep the official release fingerprint below.
        String expected = CertificatePin.expected(
                BuildConfig.SIGNING_CERT_SHA256, EXPECTED_CERT_SHA256);
        String actual = certificateSha256(context);
        if (actual != null && !CertificatePin.matches(expected, actual)) {
            Log.e(TAG, "Certificate mismatch: " + actual);
            return "signature";
        }
        return null;
    }

    /** SHA-256 of the APK's first signing certificate, lowercase hex. */
    public static String certificateSha256(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            String pkg = context.getPackageName();
            byte[] cert = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo signing = info.signingInfo;
                if (signing != null) {
                    Signature[] sigs = signing.getApkContentsSigners();
                    if (sigs != null && sigs.length > 0) cert = sigs[0].toByteArray();
                }
            } else {
                PackageInfo info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                if (info.signatures != null && info.signatures.length > 0) {
                    cert = info.signatures[0].toByteArray();
                }
            }
            if (cert == null) return null;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(cert);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Turns a reason code into the localized sentence shown on the black
     * security screen.  Unknown codes fall back to the generic body text.
     */
    public static String localize(Context context, String reason) {
        if (reason == null) reason = "unknown";
        if ("debugger".equals(reason)) return context.getString(R.string.security_reason_debugger);
        if ("frida".equals(reason)) return context.getString(R.string.security_reason_frida);
        if ("xposed".equals(reason)) return context.getString(R.string.security_reason_xposed);
        if ("magisk".equals(reason)) return context.getString(R.string.security_reason_magisk);
        if ("emulator".equals(reason)) return context.getString(R.string.security_reason_emulator);
        if ("signature".equals(reason)) return context.getString(R.string.security_reason_signature);
        if (reason.startsWith("hook:")) {
            return context.getString(R.string.security_reason_hook, reason.substring(5));
        }
        return context.getString(R.string.security_threat_body);
    }

    /**
     * 4.6.0 — detects a rooted environment without treating it as tampering.
     * Checks loaded modules in {@code /proc/self/maps} and the well-known
     * systemless-root paths.  Returns true when any marker is present.
     */
    public static boolean hasRootEnvironment(String maps) {
        if (maps != null) {
            String lower = maps.toLowerCase(Locale.US);
            for (String marker : ROOT_MARKERS) {
                if (lower.contains(marker)) return true;
            }
        }
        String[] rootPaths = {
                "/sbin/.magisk", "/data/adb/magisk", "/data/adb/modules",
                "/data/adb/ksu", "/data/adb/ksud",
                "/system/app/Superuser.apk", "/system/xbin/su", "/system/bin/su",
                "/sbin/su", "/su/bin/su"
        };
        for (String path : rootPaths) {
            try {
                if (new File(path).exists()) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** Convenience overload used by callers that have no maps snapshot. */
    public static boolean hasRootEnvironment() {
        return hasRootEnvironment(readText(new File("/proc/self/maps")));
    }

    private static boolean isEmulator() {
        String fp = lower(Build.FINGERPRINT);
        String model = lower(Build.MODEL);
        String hardware = lower(Build.HARDWARE);
        String product = lower(Build.PRODUCT);
        String brand = lower(Build.BRAND);
        String device = lower(Build.DEVICE);
        String board = lower(Build.BOARD);
        String combined = fp + " " + model + " " + hardware + " " + product + " "
                + brand + " " + device + " " + board;
        for (String marker : EMULATOR_MARKERS) {
            if (combined.contains(marker)) return true;
        }
        // QEMU exposes its own kernel marker on most emulator images.
        String cpu = readText(new File("/proc/cpuinfo"));
        return cpu != null && lower(cpu).contains("qemu");
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US);
    }

    /** Reads a small proc/text file without following symlinks. */
    private static String readText(File file) {
        if (file == null || !file.isFile() || file.length() > 4L * 1024 * 1024) return null;
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder(4096);
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > 1024 * 1024) break;
            }
            reader.close();
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Persists a local incident report and mirrors it to LogManager + Logcat. */
    public static File record(Context context, String reason) {
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String body = "Juzoor security incident\n"
                + "Time: " + stamp + "\n"
                + "Reason: " + reason + "\n"
                + "Package: " + context.getPackageName() + "\n"
                + "Version: " + Prefs.VERSION + "\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Fingerprint: " + Build.FINGERPRINT + "\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "© 2027 Ramy El-Banna — all rights reserved.\n";
        File out = null;
        try {
            File dir = LogManager.getLogDir();
            if (dir == null) dir = context.getCacheDir();
            if (!dir.exists()) dir.mkdirs();
            out = new File(dir, "security-alert-" + System.currentTimeMillis() + ".txt");
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(body.getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
        // Required 4.5.0 logcat contract.
        Log.e(TAG, "Tamper detected: " + reason);
        LogManager.e("SECURITY ALERT: " + reason + " — " + body.replace('\n', ' '));
        return out;
    }
}
