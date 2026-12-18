package org.hyf.farming.data;

import java.util.*;

/**
 * In-memory stand-in for the app's SQLite helper. It answers exactly the queries that Agro and LocalAssistant issue,
 * so their unchanged source can run on a desktop JVM. FTS4 MATCH is emulated: 'simple' tokenizer, OR of prefix terms.
 */
public final class Db {
    public final List<Row> articles = new ArrayList<>();
    /** hourly readings: ts "yyyy-MM-dd HH:mm", temperature, humidity, rain, soil_moisture (NaN = null) */
    public final List<double[]> readings = new ArrayList<>();
    public final List<String> readingTs = new ArrayList<>();
    public final List<Double> forecastRain = new ArrayList<>();

    public void addReading(String ts, double t, double rh, double rain, double sm) {
        readingTs.add(ts); readings.add(new double[]{t, rh, rain, sm});
    }

    private static Set<String> tokens(String s) {
        Set<String> out = new HashSet<>();
        for (String t : s.toLowerCase(Locale.US).split("[^a-z0-9]+")) if (!t.isEmpty()) out.add(t);
        return out;
    }

    public List<Row> rows(String sql, Object... a) {
        List<Row> out = new ArrayList<>();
        if (sql.contains("articles_fts MATCH")) {
            List<String> prefixes = new ArrayList<>();
            for (String p : a[0].toString().split(" OR ")) prefixes.add(p.replace("*", "").trim());
            for (Row r : articles) {
                Set<String> tok = tokens(r.s("title") + " " + r.s("summary") + " " + r.s("body") + " " + r.s("tags"));
                boolean hit = false;
                for (String p : prefixes) for (String t : tok) if (t.startsWith(p)) { hit = true; break; }
                if (hit) { Row c = new Row(); c.putAll(r); out.add(c); }
                if (out.size() >= 60) break;
            }
            return out;
        }
        if (sql.contains("GROUP BY day") && sql.contains("MAX(temperature)")) {
            String from = a[1].toString();
            TreeMap<String, double[]> days = new TreeMap<>(); // tmax tmin tsum n rainsum nrain
            for (int i = 0; i < readings.size(); i++) {
                String ts = readingTs.get(i); double[] v = readings.get(i);
                if (ts.compareTo(from) < 0 || Double.isNaN(v[0])) continue;
                double[] d = days.computeIfAbsent(ts.substring(0, 10), k -> new double[]{-1e9, 1e9, 0, 0, 0, 0});
                d[0] = Math.max(d[0], v[0]); d[1] = Math.min(d[1], v[0]); d[2] += v[0]; d[3]++;
                if (!Double.isNaN(v[2])) { d[4] += v[2]; d[5]++; }
            }
            for (Map.Entry<String, double[]> e : days.entrySet()) {
                double[] d = e.getValue(); Row r = new Row();
                r.put("day", e.getKey()); r.put("tmax", "" + d[0]); r.put("tmin", "" + d[1]);
                r.put("tmean", "" + d[2] / d[3]); r.put("rain", "" + d[4]); r.put("nrain", "" + (int) d[5]);
                out.add(r);
            }
            return out;
        }
        if (sql.contains("FROM forecasts")) {
            for (int i = 0; i < Math.min(3, forecastRain.size()); i++) { Row r = new Row(); r.put("rain", "" + forecastRain.get(i)); out.add(r); }
            return out;
        }
        if (sql.contains("FROM readings WHERE sensor_id=? ORDER BY ts DESC LIMIT ?")) {
            int n = (Integer) a[1];
            for (int i = Math.max(0, readings.size() - n); i < readings.size(); i++) {
                Row r = new Row(); double[] v = readings.get(i);
                r.put("ts", readingTs.get(i)); r.put("temperature", "" + v[0]); r.put("humidity", "" + v[1]); out.add(r);
            }
            return out;
        }
        throw new IllegalArgumentException("unexpected query: " + sql);
    }

    public Row row(String sql, Object... a) {
        if (sql.contains("soil_moisture IS NOT NULL")) {
            for (int i = readings.size() - 1; i >= 0; i--)
                if (!Double.isNaN(readings.get(i)[3])) { Row r = new Row(); r.put("soil_moisture", "" + readings.get(i)[3]); return r; }
            return null;
        }
        List<Row> l = rows(sql, a);
        return l.isEmpty() ? null : l.get(0);
    }
}
