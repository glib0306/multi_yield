package org.hyf.farming.core;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Backup encryption (NFR-03) and hashing helpers that do not depend on Android classes. */
public class CryptoTest {

    @Test
    public void sha256KnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                Crypto.sha256Hex("abc".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    public void kidIsFirst16HexOfSha256() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = g.generateKeyPair();
        byte[] spki = kp.getPublic().getEncoded();
        assertEquals(Crypto.sha256Hex(spki).substring(0, 16), Crypto.kid(spki));
        assertEquals(16, Crypto.kid(spki).length());
    }

    @Test
    public void backupEncryptDecryptRoundTrip() throws Exception {
        byte[] plain = "field,crop\nF-01,Rice\n".getBytes(StandardCharsets.UTF_8);
        byte[] enc = Crypto.encrypt(plain, "correct horse");
        assertTrue(new String(enc, 0, 6, StandardCharsets.US_ASCII).equals("HYFBK1"));
        assertArrayEquals(plain, Crypto.decrypt(enc, "correct horse"));
        // fresh salt and IV each time
        assertNotEquals(Crypto.sha256Hex(enc), Crypto.sha256Hex(Crypto.encrypt(plain, "correct horse")));
    }

    @Test
    public void wrongPasswordIsRejected() throws Exception {
        byte[] enc = Crypto.encrypt(new byte[]{1, 2, 3}, "right-password");
        try {
            Crypto.decrypt(enc, "wrong-password");
            fail("expected failure");
        } catch (Exception e) {
            assertTrue(e.getMessage().contains("Wrong password"));
        }
    }

    @Test
    public void tamperedBackupIsRejected() throws Exception {
        byte[] enc = Crypto.encrypt(new byte[200], "pw-12345678");
        enc[enc.length - 40] ^= 1;
        try {
            Crypto.decrypt(enc, "pw-12345678");
            fail("expected failure");
        } catch (Exception e) {
            assertTrue(e.getMessage().contains("damaged"));
        }
    }

    @Test
    public void notABackupFile() {
        try {
            Crypto.decrypt("PK\u0003\u0004 this is a zip".getBytes(StandardCharsets.ISO_8859_1), "x");
            fail("expected failure");
        } catch (Exception e) {
            assertTrue(e.getMessage().contains("Not an HYF backup"));
        }
    }

    @Test
    public void kdfIsDeterministicAndSaltDependent() throws Exception {
        byte[] a = Crypto.kdf("pw".toCharArray(), new byte[16], 1000);
        byte[] b = Crypto.kdf("pw".toCharArray(), new byte[16], 1000);
        byte[] salt = new byte[16];
        salt[0] = 1;
        byte[] c = Crypto.kdf("pw".toCharArray(), salt, 1000);
        assertArrayEquals(a, b);
        assertEquals(32, a.length);
        assertNotEquals(Crypto.sha256Hex(a), Crypto.sha256Hex(c));
    }

    @Test
    public void installationIdFormat() {
        for (int i = 0; i < 50; i++) assertTrue(Crypto.newInstallationId().matches("\\d{4}-\\d{4}-\\d{4}-\\d{4}"));
    }
}
