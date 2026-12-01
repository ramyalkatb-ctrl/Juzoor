package com.ramyelbanna.juzoor.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CertificatePinTest {

    @Test
    public void matchesOnlyTheExactFingerprint() {
        String sha = "10fe3a89d76aa568fdb6ad0e3eb602cfcb03100cfc7875a59b3732a5efcaf76e";
        assertTrue(CertificatePin.matches(sha, sha.toUpperCase()));
        assertFalse(CertificatePin.matches(sha, sha.substring(1) + "0"));
        assertFalse(CertificatePin.matches("", sha));
        assertFalse(CertificatePin.matches(sha, null));
    }

    @Test
    public void buildPinWinsOverTheOfficialFallback() {
        assertEquals("build", CertificatePin.expected("build", "official"));
        assertEquals("official", CertificatePin.expected("  ", "official"));
        assertEquals("", CertificatePin.expected(null, null));
    }
}
