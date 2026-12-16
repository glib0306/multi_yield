package org.hyf.farming.core;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;

/**
 * SEC-01: Android Keystore use. A non-exportable HMAC key held by the Keystore seals the licence clock state
 * (last seen time, last trusted institutional time) so edits to the settings file are detected.
 * When the Keystore is unavailable the app degrades gracefully and simply skips the seal.
 */
public final class SecureStore {
    private SecureStore() {}

    private static final String ALIAS = "hyf_integrity_v1";

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        KeyStore.Entry e = ks.getEntry(ALIAS, null);
        if (e instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build());
        return g.generateKey();
    }

    /** HMAC-SHA256 of text with the Keystore key, or null if the Keystore is unavailable. */
    public static String mac(String text) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(key());
            return Crypto.b64(m.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean available() {
        return mac("probe") != null;
    }

    private static String clockText(Context c) {
        return Prefs.installationId(c) + "|" + Prefs.lng(c, "last_seen_ms", 0) + "|" + Prefs.lng(c, "trusted_ms", 0);
    }

    /** Re-seals the clock state after a legitimate change. */
    public static void sealClock(Context c) {
        String m = mac(clockText(c));
        if (m != null) Prefs.setStr(c, "clock_mac", m);
    }

    /** True if the clock state is unsealed (first run / no Keystore) or matches its seal. */
    public static boolean clockIntact(Context c) {
        String stored = Prefs.str(c, "clock_mac", null);
        if (stored == null) return true;
        String m = mac(clockText(c));
        return m == null || m.equals(stored);
    }
}
