package org.hyf.farming.core;

import android.content.Context;
import android.content.SharedPreferences;

/** Local settings. Nothing here is ever transmitted (OFF-01). */
public final class Prefs {
    private Prefs() {}

    public static final String[] FONT_NAMES = {"Sans", "Serif", "Condensed", "Monospace"};
    public static final String[] SIZE_NAMES = {"Small", "Medium", "Large"};
    public static final float[] SIZE_SCALE = {0.9f, 1.0f, 1.18f};

    public static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("hyf", Context.MODE_PRIVATE);
    }

    public static int theme(Context c) { return clamp(sp(c).getInt("theme", 0), Palette.ALL.length); }
    public static int font(Context c) { return clamp(sp(c).getInt("font", 0), FONT_NAMES.length); }
    public static int size(Context c) { return clamp(sp(c).getInt("size", 1), SIZE_NAMES.length); }

    public static void setInt(Context c, String key, int v) { sp(c).edit().putInt(key, v).apply(); }
    public static String str(Context c, String key, String def) { return sp(c).getString(key, def); }
    public static void setStr(Context c, String key, String v) { sp(c).edit().putString(key, v).apply(); }
    public static long lng(Context c, String key, long def) { return sp(c).getLong(key, def); }
    public static void setLong(Context c, String key, long v) { sp(c).edit().putLong(key, v).apply(); }
    public static float flt(Context c, String key, float def) { return sp(c).getFloat(key, def); }
    public static void setFlt(Context c, String key, float v) { sp(c).edit().putFloat(key, v).apply(); }

    /** A stamp that changes whenever an appearance setting changes, so open screens can re-create. */
    public static String appearanceStamp(Context c) { return theme(c) + ":" + font(c) + ":" + size(c); }

    /** ACC-01: installation identifier, created once, shown as four groups of four digits. Not a secret. */
    public static String installationId(Context c) {
        String id = str(c, "installation_id", null);
        if (id == null) {
            id = Crypto.newInstallationId();
            setStr(c, "installation_id", id);
        }
        return id;
    }

    public static boolean registered(Context c) { return str(c, "pw_hash", null) != null; }

    private static int clamp(int v, int n) { return v < 0 || v >= n ? 0 : v; }
}
