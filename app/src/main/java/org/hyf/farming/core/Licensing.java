package org.hyf.farming.core;

import android.content.Context;

import org.hyf.farming.data.Db;
import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * LIC-01..LIC-04: signed, installation-bound entitlements verified entirely on the device.
 * Limitation (LIC-04): offline expiry cannot be guaranteed against a compromised device.
 */
public final class Licensing {
    private Licensing() {}

    public static final String[] FEATURES = {"forecast", "question", "registration", "request"};
    public static final String[] FEATURE_NAMES = {"Forecast", "Question Service", "Product Registration", "Purchase Request"};

    private static final long DAY = 24L * 3600 * 1000;

    /** LIC-04: detects significant clock rollback against the last seen and last trusted institutional time. */
    private static long lastCheck = 0;
    private static final long RECHECK = 10 * 60 * 1000L;

    /**
     * LIC-04: detects significant clock rollback against the last seen and last trusted institutional time.
     * The stored times are sealed with an Android Keystore key (SEC-01), so editing them is also detected.
     */
    public static synchronized void checkClock(Context c) {
        long now = System.currentTimeMillis();
        boolean force = lastCheck == 0 || Math.abs(now - lastCheck) > RECHECK;
        if (!force) return;
        lastCheck = now;
        long last = Prefs.lng(c, "last_seen_ms", 0);
        long trusted = Prefs.lng(c, "trusted_ms", 0);
        boolean tamper = !SecureStore.clockIntact(c);
        boolean rollback = tamper || (last > 0 && now < last - DAY) || (trusted > 0 && now < trusted - DAY);
        Prefs.sp(c).edit().putBoolean("clock_rollback", rollback).putBoolean("clock_tamper", tamper).apply();
        if (!rollback && now > last) {
            Prefs.setLong(c, "last_seen_ms", now);
            SecureStore.sealClock(c);
        }
    }

    /** Forces the next {@link #checkClock} to run (after importing a licence that moves the trusted time). */
    public static synchronized void recheck() { lastCheck = 0; }

    public static boolean clockRolledBack(Context c) {
        return Prefs.sp(c).getBoolean("clock_rollback", false);
    }

    public static String clockMessage(Context c) {
        if (!clockRolledBack(c)) return null;
        if (Prefs.sp(c).getBoolean("clock_tamper", false))
            return "The licence time records on this device were changed outside the app. Licensed features are paused; your data is preserved. "
                    + "Import a current licence from the institute to re-establish trusted time.";
        return "The device clock appears to be earlier than a time this app has already seen. "
                + "Set the correct date and time. Licensed features are paused until then; your data is preserved.";
    }

    public static boolean entitled(Context c, String feature) {
        if (clockRolledBack(c)) return false;
        String id = Prefs.installationId(c);
        return Db.get(c).scalar("SELECT 1 FROM licenses WHERE installation=? AND valid_from<=? AND valid_until>=? AND (',' || entitlements || ',') LIKE ?"
                        + " AND serial NOT IN (SELECT value FROM revocations WHERE kind='license')",
                id, Dates.today(), Dates.today(), "%," + feature + ",%") != null;
    }

    public static String validUntil(Context c, String feature) {
        return Db.get(c).scalar("SELECT MAX(valid_until) FROM licenses WHERE installation=? AND (',' || entitlements || ',') LIKE ?",
                Prefs.installationId(c), "%," + feature + ",%");
    }

    /** Verifies and stores a .hyflicense file. Returns a human-readable summary or throws with the reason. */
    public static String importLicense(Context c, String text) throws Exception {
        Crypto.Verified v = Crypto.verifyEnvelope(c, text, "license");
        JSONObject p = v.payload;
        String serial = p.getString("serial");
        String inst = p.getString("installation");
        if (!inst.equals(Prefs.installationId(c)))
            throw new Exception("This license was issued for installation " + inst + ", not this device (" + Prefs.installationId(c) + ").");
        Db db = Db.get(c);
        if (db.scalar("SELECT 1 FROM revocations WHERE kind='license' AND value=?", serial) != null)
            throw new Exception("License serial " + serial + " has been revoked by the institution.");
        if (db.scalar("SELECT 1 FROM licenses WHERE serial=?", serial) != null)
            throw new Exception("License serial " + serial + " has already been imported.");
        JSONArray ents = p.getJSONArray("entitlements");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ents.length(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ents.getString(i));
        }
        String from = p.getString("valid_from"), until = p.getString("valid_until"), issued = p.optString("issued", from);
        if (Dates.parse(from) == null || Dates.parse(until) == null || Dates.parse(until).isBefore(Dates.parse(from)))
            throw new Exception("License validity dates are invalid.");
        db.exec("INSERT INTO licenses(serial, installation, entitlements, valid_from, valid_until, issued, imported) VALUES(?,?,?,?,?,?,?)",
                serial, inst, sb.toString(), from, until, issued, Dates.now());
        LocalDate iss = Dates.parse(issued);
        if (iss != null) {
            long ms = iss.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            if (ms > Prefs.lng(c, "trusted_ms", 0)) Prefs.setLong(c, "trusted_ms", ms);
        }
        // a valid institutional licence re-establishes trusted time
        Prefs.sp(c).edit().putBoolean("clock_tamper", false).commit();
        SecureStore.sealClock(c);
        db.audit("license.import", serial + " " + sb);
        recheck();
        checkClock(c);
        return "License " + serial + " imported.\nEntitlements: " + sb + "\nValid " + from + " to " + until;
    }
}
