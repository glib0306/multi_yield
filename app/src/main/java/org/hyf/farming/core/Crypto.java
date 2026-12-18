package org.hyf.farming.core;

import android.content.Context;
import android.util.Base64;

import org.hyf.farming.R;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * SEC-01 password hashing, PKG-01/LIC-02 signature verification and DATA-02 backup encryption.
 * Everything runs locally with the platform crypto provider.
 */
public final class Crypto {
    private Crypto() {}

    private static final SecureRandom RNG = new SecureRandom();
    private static final int KDF_ITERATIONS = 60000;

    public static String newInstallationId() {
        StringBuilder sb = new StringBuilder();
        for (int g = 0; g < 4; g++) {
            if (g > 0) sb.append('-');
            for (int i = 0; i < 4; i++) sb.append(RNG.nextInt(10));
        }
        return sb.toString();
    }

    public static byte[] random(int n) {
        byte[] b = new byte[n];
        RNG.nextBytes(b);
        return b;
    }

    public static byte[] kdf(char[] password, byte[] salt, int iterations) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    }

    /** Returns "iterations$saltB64$hashB64". */
    public static String hashPassword(String password) throws Exception {
        byte[] salt = random(16);
        byte[] h = kdf(password.toCharArray(), salt, KDF_ITERATIONS);
        return KDF_ITERATIONS + "$" + b64(salt) + "$" + b64(h);
    }

    public static boolean checkPassword(String password, String stored) {
        try {
            String[] p = stored.split("\\$");
            byte[] salt = unb64(p[1]);
            byte[] want = unb64(p[2]);
            byte[] got = kdf(password.toCharArray(), salt, Integer.parseInt(p[0]));
            return MessageDigest.isEqual(want, got);
        } catch (Exception e) {
            return false;
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }
    public static byte[] unb64(String s) { return Base64.decode(s, Base64.DEFAULT); }

    // ---------------------------------------------------------------- signed packages

    /** Result of verifying a signed HYF envelope. */
    public static final class Verified {
        public final String type, kid;
        public final JSONObject payload;
        public Verified(String type, JSONObject payload, String kid) { this.type = type; this.payload = payload; this.kid = kid; }
    }

    /**
     * Verifies {"format":"hyf-signed-1","type":..,"payload":"<json text>","sha256":..,"sig":..}
     * against the institution verification key bundled in res/raw (SEC-02: mobile holds verification keys only).
     */
    public static Verified verifyEnvelope(Context c, String text, String expectedType) throws Exception {
        JSONObject env = new JSONObject(text);
        if (!"hyf-signed-1".equals(env.optString("format"))) throw new Exception("Unknown package format");
        String type = env.getString("type");
        if (expectedType != null && !expectedType.equals(type))
            throw new Exception("Wrong package type: expected " + expectedType + ", found " + type);
        String payload = env.getString("payload");
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        if (!sha256Hex(bytes).equalsIgnoreCase(env.optString("sha256")))
            throw new Exception("Integrity check failed (SHA-256 mismatch)");
        byte[] sig = unb64(env.getString("sig"));
        String wanted = env.optString("kid", "");
        if (!wanted.isEmpty() && isRevoked(c, "key", wanted))
            throw new Exception("The package was signed with key " + wanted + ", which the institution has revoked.");
        for (TrustedKey k : trustedKeys(c)) {
            if (!wanted.isEmpty() && !wanted.equals(k.kid)) continue;
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(k.key);
            s.update(bytes);
            if (s.verify(sig)) return new Verified(type, new JSONObject(payload), k.kid);
        }
        throw new Exception(wanted.isEmpty() ? "Signature is not valid" : "Signature is not valid, or key " + wanted + " is not trusted on this device");
    }

    /** A verification key the device trusts (SEC-02): the bundled institution key or one added by a signed key-rotation package. */
    public static final class TrustedKey {
        public final String kid, origin;
        public final PublicKey key;
        TrustedKey(String kid, PublicKey key, String origin) { this.kid = kid; this.key = key; this.origin = origin; }
    }

    /** Key identifier: first 16 hex digits of SHA-256 over the X.509 SubjectPublicKeyInfo. */
    public static String kid(byte[] spki) { return sha256Hex(spki).substring(0, 16); }

    public static boolean isRevoked(Context c, String kind, String value) {
        try {
            return org.hyf.farming.data.Db.get(c).scalar("SELECT 1 FROM revocations WHERE kind=? AND value=?", kind, value) != null;
        } catch (Exception e) {
            return true; // fail closed: if revocations cannot be read, do not trust the key, licence or voucher
        }
    }

    public static java.util.List<TrustedKey> trustedKeys(Context c) throws Exception {
        java.util.List<TrustedKey> out = new java.util.ArrayList<>();
        byte[] bundled = unb64(new String(readAll(c.getResources().openRawResource(R.raw.institution_pub)), StandardCharsets.UTF_8).trim());
        String bk = kid(bundled);
        KeyFactory kf = KeyFactory.getInstance("EC");
        if (!isRevoked(c, "key", bk)) out.add(new TrustedKey(bk, kf.generatePublic(new X509EncodedKeySpec(bundled)), "bundled"));
        try {
            for (org.hyf.farming.data.Row r : org.hyf.farming.data.Db.get(c).rows(
                    "SELECT kid, pub, package_id FROM trusted_keys WHERE kid NOT IN (SELECT value FROM revocations WHERE kind='key')")) {
                out.add(new TrustedKey(r.s("kid"), kf.generatePublic(new X509EncodedKeySpec(unb64(r.s("pub")))), "package " + r.s("package_id")));
            }
        } catch (Exception ignored) {
            // database not ready: the bundled key still verifies
        }
        if (out.isEmpty()) throw new Exception("No trusted institution key remains on this device. Reinstall the app from the institute.");
        return out;
    }

    // ---------------------------------------------------------------- sealed packages (encrypted for the institution)

    /**
     * Encrypts a payload for the institution (ECIES: ephemeral P-256 ECDH, SHA-256 KDF, AES-256-GCM).
     * Only the holder of the institution's encryption private key can open it (HyfSigner "open").
     */
    public static String seal(Context c, String type, byte[] plain) throws Exception {
        InputStream in = c.getResources().openRawResource(R.raw.institution_enc_pub);
        String b64 = new String(readAll(in), StandardCharsets.UTF_8).trim();
        PublicKey inst = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(unb64(b64)));
        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("EC");
        g.initialize(new java.security.spec.ECGenParameterSpec("secp256r1"));
        java.security.KeyPair eph = g.generateKeyPair();
        javax.crypto.KeyAgreement ka = javax.crypto.KeyAgreement.getInstance("ECDH");
        ka.init(eph.getPrivate());
        ka.doPhase(inst, true);
        byte[] key = MessageDigest.getInstance("SHA-256").digest(ka.generateSecret());
        byte[] iv = random(12);
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = ci.doFinal(plain);
        JSONObject env = new JSONObject();
        env.put("format", "hyf-sealed-1");
        env.put("type", type);
        env.put("epk", b64(eph.getPublic().getEncoded()));
        env.put("iv", b64(iv));
        env.put("ct", b64(ct));
        env.put("sha256", sha256Hex(plain));
        return env.toString();
    }

    // ---------------------------------------------------------------- backup encryption

    private static final byte[] MAGIC = "HYFBK1".getBytes(StandardCharsets.US_ASCII);

    /** AES-256-GCM with a PBKDF2 key; GCM authentication provides integrity verification. */
    public static byte[] encrypt(byte[] plain, String password) throws Exception {
        byte[] salt = random(16), iv = random(12);
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(kdf(password.toCharArray(), salt, KDF_ITERATIONS), "AES"),
                new GCMParameterSpec(128, iv));
        byte[] ct = ci.doFinal(plain);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(MAGIC);
        out.write(salt);
        out.write(iv);
        out.write(ct);
        return out.toByteArray();
    }

    public static byte[] decrypt(byte[] data, String password) throws Exception {
        for (int i = 0; i < MAGIC.length; i++)
            if (data.length < 34 || data[i] != MAGIC[i]) throw new Exception("Not an HYF backup file");
        byte[] salt = new byte[16], iv = new byte[12];
        System.arraycopy(data, 6, salt, 0, 16);
        System.arraycopy(data, 22, iv, 0, 12);
        Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
        ci.init(Cipher.DECRYPT_MODE, new SecretKeySpec(kdf(password.toCharArray(), salt, KDF_ITERATIONS), "AES"),
                new GCMParameterSpec(128, iv));
        try {
            return ci.doFinal(data, 34, data.length - 34);
        } catch (javax.crypto.AEADBadTagException e) {
            throw new Exception("Wrong password or the backup file is damaged");
        }
    }

    public static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        try {
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
        return out.toByteArray();
    }
}
