package org.hyf.farming.data;

import java.util.LinkedHashMap;

/** One result row, column name to string value. */
public final class Row extends LinkedHashMap<String, String> {
    public String s(String k) {
        String v = get(k);
        return v == null ? "" : v;
    }

    public double d(String k) {
        try {
            return Double.parseDouble(get(k));
        } catch (Exception e) {
            return 0;
        }
    }

    public long l(String k) {
        try {
            return Long.parseLong(get(k));
        } catch (Exception e) {
            return (long) d(k);
        }
    }

    public int i(String k) { return (int) l(k); }

    public boolean b(String k) { return l(k) != 0; }
}
