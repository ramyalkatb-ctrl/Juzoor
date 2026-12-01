package com.ramyelbanna.juzoor.core;

import android.content.Context;
import android.provider.Settings;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Offline Trial / Premium licensing for Juzoor.
 *
 * <p>Every installation starts on <b>Trial</b>.  Premium is unlocked by one of
 * the serial codes hard-coded in {@link #VALID_SERIALS}.  A successful
 * activation stores an HMAC-SHA256 token derived from the device fingerprint
 * and the serial; the token is re-computed on every launch so a copied
 * preference file cannot move a license to another device.  A serial can only
 * be used once per device.</p>
 *
 * <p>The whole system is 100% offline: no network, no server, no analytics.</p>
 */
public final class LicenseManager {

    /** Never ship this secret in a public repository. */
    private static final String SECRET = "Juzoor/4.3.0/RamiElBanna/2027/\u00A7-GoldKey";

    /** Hard-coded Premium serials (JUZ-PREM-XXXX-YYYY). */
    public static final Set<String> VALID_SERIALS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "JUZ-PREM-0179-DCD4", "JUZ-PREM-8CDA-3A43", "JUZ-PREM-80A3-056E", "JUZ-PREM-EF48-B36F",
            "JUZ-PREM-2613-6EC4", "JUZ-PREM-588D-1E5E", "JUZ-PREM-7464-AC69", "JUZ-PREM-F051-D2F4",
            "JUZ-PREM-9199-FEE1", "JUZ-PREM-FBAF-0D16", "JUZ-PREM-2FA5-A8BC", "JUZ-PREM-62A7-0A25",
            "JUZ-PREM-286D-8FAA", "JUZ-PREM-B941-FAEE", "JUZ-PREM-C455-4EEA", "JUZ-PREM-274D-1851",
            "JUZ-PREM-2F50-A09F", "JUZ-PREM-FE8B-545E", "JUZ-PREM-E280-DA0B", "JUZ-PREM-6B18-1F3E",
            "JUZ-PREM-6517-4439", "JUZ-PREM-1A4F-F527", "JUZ-PREM-8165-14A4", "JUZ-PREM-FD40-7A79",
            "JUZ-PREM-099B-CFE8", "JUZ-PREM-3B38-6C92", "JUZ-PREM-15E4-E8A0", "JUZ-PREM-DF47-ECAF",
            "JUZ-PREM-743A-4F47", "JUZ-PREM-983C-51AC", "JUZ-PREM-4F9B-3542", "JUZ-PREM-2BDC-4A5F",
            "JUZ-PREM-C79E-3CDC", "JUZ-PREM-358E-3832", "JUZ-PREM-CD0E-1845", "JUZ-PREM-2F9A-55E7",
            "JUZ-PREM-0CF7-837A", "JUZ-PREM-4065-6C22", "JUZ-PREM-8623-BAD9", "JUZ-PREM-D0CB-B5AB",
            "JUZ-PREM-0CB0-D4CB", "JUZ-PREM-5877-607C", "JUZ-PREM-DEAA-3C56", "JUZ-PREM-1D1E-033D",
            "JUZ-PREM-E24B-5203", "JUZ-PREM-6DFC-3C0F", "JUZ-PREM-C76B-2834", "JUZ-PREM-D78E-8281",
            "JUZ-PREM-6C3F-2866", "JUZ-PREM-EF04-54BE")));

    /** Outcome of an activation attempt.  The UI maps this to a localized string. */
    public enum Result {
        OK,
        EMPTY,
        INVALID,
        ALREADY_PREMIUM,
        DEVICE_MISMATCH,
        TAMPERED
    }

    private LicenseManager() {
    }

    /** Stable, privacy-preserving device fingerprint (ANDROID_ID + package). */
    public static String deviceId(Context context) {
        String androidId = "";
        try {
            androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Throwable ignored) {
        }
        if (androidId == null) androidId = "";
        String raw = androidId + "|" + context.getPackageName() + "|" + (android.os.Build.FINGERPRINT == null ? "" : android.os.Build.FINGERPRINT);
        return sha256Hex(raw);
    }

    /** True when a valid, device-bound Premium license is present. */
    public static boolean isPremium(Context context) {
        if (!Prefs.licensePremium()) return false;
        String serial = Prefs.licenseSerial();
        String token = Prefs.licenseToken();
        String device = Prefs.licenseDevice();
        if (serial.isEmpty() || token.isEmpty() || device.isEmpty()) return false;
        if (!VALID_SERIALS.contains(normalize(serial))) return false;
        // The license must belong to *this* device and the token must match.
        if (!device.equals(deviceId(context))) return false;
        String expected = hmac(device, normalize(serial));
        return constantTimeEquals(expected, token);
    }

    /** True while the app is running on the Trial tier. */
    public static boolean isTrial(Context context) {
        return !isPremium(context);
    }

    /** Human readable tier label used by the UI. */
    public static String tierLabel(Context context) {
        return isPremium(context) ? "PREMIUM" : "TRIAL";
    }

    /**
     * Attempts to activate {@code rawCode} on this device.
     *
     * <p>On success the Premium flag, serial, device fingerprint and HMAC token
     * are persisted, and the activation is written to the Juzoor log.</p>
     */
    public static Result activate(Context context, String rawCode) {
        String code = normalize(rawCode);
        if (code.isEmpty()) {
            LogManager.w("Activation Failed \u2014 empty serial");
            return Result.EMPTY;
        }
        if (!VALID_SERIALS.contains(code)) {
            LogManager.w("Activation Failed \u2014 unknown serial " + mask(code));
            return Result.INVALID;
        }
        String device = deviceId(context);
        if (Prefs.licensePremium()) {
            // One serial per device: a different serial cannot replace the
            // existing one, and the same serial is simply "already active".
            String existing = normalize(Prefs.licenseSerial());
            if (existing.equals(code)) {
                LogManager.i("Activation skipped \u2014 serial already active on this device");
                return Result.ALREADY_PREMIUM;
            }
            LogManager.w("Activation Failed \u2014 device already bound to another serial");
            return Result.DEVICE_MISMATCH;
        }
        String token = hmac(device, code);
        Prefs.setLicensePremium(true);
        Prefs.setLicenseSerial(code);
        Prefs.setLicenseToken(token);
        Prefs.setLicenseDevice(device);
        Prefs.setLicenseSince(System.currentTimeMillis());
        LogManager.s("Activation Successful \u2014 Premium unlocked (" + mask(code) + ")");
        // MANDATORY (4.3.0): dedicated logcat line for the unlock event.
        android.util.Log.d("License", "Activation Successful - Unlocked All Features");
        return Result.OK;
    }

    /**
     * Re-validates the stored license.  If the token no longer matches (for
     * example the preferences were copied from another device) the license is
     * revoked and a tamper event is logged.
     */
    public static boolean verify(Context context) {
        if (!Prefs.licensePremium()) return false;
        if (isPremium(context)) return true;
        Prefs.clearLicense();
        LogManager.e("License tamper detected \u2014 Premium revoked");
        return false;
    }

    /** Deactivates Premium and returns the app to Trial. */
    public static void deactivate() {
        Prefs.clearLicense();
        LogManager.i("License deactivated \u2014 back to Trial");
    }

    /* --- helpers --- */

    /** Uppercases, trims and strips spaces so users can paste with formatting. */
    public static String normalize(String code) {
        if (code == null) return "";
        return code.trim().toUpperCase(Locale.US).replace(" ", "").replace("\u2013", "-");
    }

    private static String mask(String code) {
        if (code.length() <= 9) return "****";
        return code.substring(0, 9) + "****" + code.substring(code.length() - 2);
    }

    private static String hmac(String device, String serial) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal((device + "|" + serial).getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] out = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        byte[] x = a.getBytes(StandardCharsets.UTF_8);
        byte[] y = b.getBytes(StandardCharsets.UTF_8);
        if (x.length != y.length) return false;
        int diff = 0;
        for (int i = 0; i < x.length; i++) diff |= x[i] ^ y[i];
        return diff == 0;
    }
}
