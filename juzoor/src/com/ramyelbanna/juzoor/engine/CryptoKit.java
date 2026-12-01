package com.ramyelbanna.juzoor.engine;

import android.content.Context;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Juzoor 4.3.0 - local certificate generator.
 *
 * <p>Generates an RSA-2048 key pair, a self-signed X.509 v3 certificate and a
 * PKCS#12 keystore entirely on the device.  The DER structures are assembled
 * by hand so no external crypto provider (BouncyCastle) is required, keeping
 * the app 100% offline and dependency-free.</p>
 */
public final class CryptoKit {

    private CryptoKit() {
    }

    private static final String SIG_OID = "1.2.840.113549.1.1.11"; // sha256WithRSAEncryption
    private static final String RSA_OID = "1.2.840.113549.1.1.1";  // rsaEncryption
    private static final String CN_OID = "2.5.4.3";
    private static final String O_OID = "2.5.4.10";
    private static final String C_OID = "2.5.4.6";

    public static String generate(Context ctx, File out) throws Exception {
        String alias = "juzoor";
        String password = "juzoor2027";
        String cn = "Juzoor Local Signing";

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048, new SecureRandom());
        KeyPair kp = kpg.generateKeyPair();

        byte[] tbs = tbsCertificate(kp, cn);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(kp.getPrivate());
        signer.update(tbs);
        byte[] sig = signer.sign();

        byte[] certDer = seq(concat(tbs, seq(oid(SIG_OID), nul()), bitString(sig)));
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        X509Certificate cert = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(certDer));

        File certFile = new File(out, "juzoor-local.crt");
        FileOutputStream cfos = new FileOutputStream(certFile);
        cfos.write(certDer);
        cfos.close();

        File pem = new File(out, "juzoor-local.pem");
        FileOutputStream pfos = new FileOutputStream(pem);
        pfos.write("-----BEGIN CERTIFICATE-----\n".getBytes("UTF-8"));
        String b64 = android.util.Base64.encodeToString(certDer, android.util.Base64.NO_WRAP);
        for (int i = 0; i < b64.length(); i += 64) {
            pfos.write((b64.substring(i, Math.min(i + 64, b64.length())) + "\n").getBytes("UTF-8"));
        }
        pfos.write("-----END CERTIFICATE-----\n".getBytes("UTF-8"));
        pfos.close();

        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry(alias, kp.getPrivate(), password.toCharArray(), new Certificate[]{cert});
        File ksFile = new File(out, "juzoor-local.p12");
        FileOutputStream kfos = new FileOutputStream(ksFile);
        ks.store(kfos, password.toCharArray());
        kfos.close();

        LogManager.s("Local certificate generated: " + certFile.getName());

        StringBuilder sb = new StringBuilder();
        sb.append("LOCAL CERTIFICATE GENERATOR\n===========================\n\n");
        sb.append("Algorithm   : RSA 2048 / SHA-256 with RSA\n");
        sb.append("Subject     : CN=").append(cn).append(", O=Juzoor, C=EG\n");
        sb.append("Serial      : ").append(cert.getSerialNumber().toString(16)).append("\n");
        sb.append("Valid from  : ").append(cert.getNotBefore()).append("\n");
        sb.append("Valid to    : ").append(cert.getNotAfter()).append("\n");
        sb.append("SHA-256     : ").append(PremiumToolkit.hex(
                java.security.MessageDigest.getInstance("SHA-256").digest(certDer))).append("\n\n");
        sb.append("Files written (all local):\n");
        sb.append("  ").append(certFile.getAbsolutePath()).append("\n");
        sb.append("  ").append(pem.getAbsolutePath()).append("\n");
        sb.append("  ").append(ksFile.getAbsolutePath()).append("\n\n");
        sb.append("Keystore alias    : ").append(alias).append("\n");
        sb.append("Keystore password : ").append(password).append("\n\n");
        sb.append("Sign an APK with apksigner using this PKCS#12 file.  Keep it offline;\n");
        sb.append("regenerate for every distribution channel.\n");
        return sb.toString();
    }

    /* ---------------------- DER construction ---------------------- */

    private static byte[] tbsCertificate(KeyPair kp, String cn) throws Exception {
        byte[] version = explicit(0, integer(BigInteger.valueOf(2)));
        byte[] serial = integer(new BigInteger(64, new SecureRandom()).abs().add(BigInteger.ONE));
        byte[] sigAlg = seq(oid(SIG_OID), nul());
        byte[] issuer = name(cn);
        byte[] validity = seq(utc(new Date(System.currentTimeMillis() - 86400000L)),
                utc(new Date(System.currentTimeMillis() + 3650L * 86400000L)));
        byte[] subject = name(cn);
        byte[] spki = subjectPublicKeyInfo((RSAPublicKey) kp.getPublic());
        return seq(concat(version, serial, sigAlg, issuer, validity, subject, spki));
    }

    private static byte[] subjectPublicKeyInfo(RSAPublicKey key) {
        byte[] alg = seq(oid(RSA_OID), nul());
        byte[] bits = bitString(key.getEncoded());
        return seq(concat(alg, bits));
    }

    private static byte[] name(String cn) {
        byte[] c = rdn(C_OID, "EG");
        byte[] o = rdn(O_OID, "Juzoor");
        byte[] n = rdn(CN_OID, cn);
        return seq(concat(set(c), set(o), set(n)));
    }

    private static byte[] rdn(String oid, String value) {
        return seq(oid(oid), utf8(value));
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len];
        int off = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, off, p.length);
            off += p.length;
        }
        return out;
    }

    private static byte[] tlv(int tag, byte[] content) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bos.write(tag);
        int len = content.length;
        if (len < 0x80) {
            bos.write(len);
        } else if (len < 0x100) {
            bos.write(0x81);
            bos.write(len);
        } else if (len < 0x10000) {
            bos.write(0x82);
            bos.write((len >> 8) & 0xff);
            bos.write(len & 0xff);
        } else {
            bos.write(0x83);
            bos.write((len >> 16) & 0xff);
            bos.write((len >> 8) & 0xff);
            bos.write(len & 0xff);
        }
        bos.write(content, 0, content.length);
        return bos.toByteArray();
    }

    private static byte[] seq(byte[]... parts) {
        return tlv(0x30, concat(parts));
    }

    private static byte[] set(byte[]... parts) {
        return tlv(0x31, concat(parts));
    }

    private static byte[] explicit(int n, byte[] content) {
        return tlv(0xA0 + n, content);
    }

    private static byte[] integer(BigInteger v) {
        return tlv(0x02, v.toByteArray());
    }

    private static byte[] nul() {
        return new byte[]{0x05, 0x00};
    }

    private static byte[] utf8(String s) {
        try {
            return tlv(0x0C, s.getBytes("UTF-8"));
        } catch (Exception e) {
            return tlv(0x0C, s.getBytes());
        }
    }

    private static byte[] bitString(byte[] data) {
        byte[] content = new byte[data.length + 1];
        content[0] = 0;
        System.arraycopy(data, 0, content, 1, data.length);
        return tlv(0x03, content);
    }

    private static byte[] utc(Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            return tlv(0x17, f.format(d).getBytes("US-ASCII"));
        } catch (Exception e) {
            return tlv(0x17, f.format(d).getBytes());
        }
    }

    private static byte[] oid(String dotted) {
        String[] parts = dotted.split("\\.");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bos.write(40 * Integer.parseInt(parts[0]) + Integer.parseInt(parts[1]));
        for (int i = 2; i < parts.length; i++) {
            long v = Long.parseLong(parts[i]);
            int groups = 1;
            long tmp = v;
            while (tmp >= 128) { tmp >>= 7; groups++; }
            for (int g = groups - 1; g >= 0; g--) {
                int b = (int) ((v >> (7 * g)) & 0x7f);
                if (g != 0) b |= 0x80;
                bos.write(b);
            }
        }
        return tlv(0x06, bos.toByteArray());
    }
}
