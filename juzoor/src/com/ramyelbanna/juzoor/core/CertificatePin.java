package com.ramyelbanna.juzoor.core;

/**
 * Juzoor 5.1.0 - compares the certificate the APK was signed with against the
 * fingerprint compiled into that same build.
 *
 * <p>The build script generates a release keystore, exports its certificate
 * and writes the SHA-256 into {@code BuildConfig.SIGNING_CERT_SHA256}.  The
 * guard therefore accepts the automatically generated release key without
 * weakening the check for any other signature.  The helper stays Android-free
 * so the comparison is covered by a normal JVM unit test.</p>
 */
public final class CertificatePin {

    private CertificatePin() {
    }

    /** True only for a non-empty, case-insensitive SHA-256 match. */
    public static boolean matches(String expected, String actual) {
        if (expected == null || actual == null) return false;
        String a = expected.trim();
        String b = actual.trim();
        return !a.isEmpty() && !b.isEmpty() && a.equalsIgnoreCase(b);
    }

    /** Picks the build-generated pin, falling back to the official hash. */
    public static String expected(String buildPin, String officialPin) {
        if (buildPin != null && !buildPin.trim().isEmpty()) return buildPin.trim();
        return officialPin == null ? "" : officialPin.trim();
    }
}
