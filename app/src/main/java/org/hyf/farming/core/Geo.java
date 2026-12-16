package org.hyf.farming.core;

import android.content.Context;

import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;
import org.hyf.farming.measure.ImageMeasure;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * GIS-01 georeferencing. The farm map shows a geographic frame (north/south/east/west, stored in settings).
 * Fields keep their real boundary in WGS-84 ("lat,lon;lat,lon…") plus a normalised 0..1 polygon for drawing.
 * GeoJSON follows RFC 7946 (lon, lat order). Nothing here touches the network.
 */
public final class Geo {
    private Geo() {}

    public static final class Frame {
        public final double north, south, east, west;

        public Frame(double north, double south, double east, double west) {
            this.north = north;
            this.south = south;
            this.east = east;
            this.west = west;
        }

        public boolean valid() {
            return north > south && east > west && north <= 90 && south >= -90 && east <= 180 && west >= -180;
        }

        public float x(double lon) { return (float) ((lon - west) / (east - west)); }
        public float y(double lat) { return (float) ((north - lat) / (north - south)); }

        public boolean contains(double lat, double lon) {
            return lat <= north && lat >= south && lon <= east && lon >= west;
        }

        public String describe() {
            return String.format(Locale.US, "N %.5f · S %.5f · E %.5f · W %.5f", north, south, east, west);
        }
    }

    public static Frame frame(Context c) {
        String s = Prefs.str(c, "geo_frame", null);
        if (s == null) return null;
        String[] p = s.split(",");
        try {
            Frame f = new Frame(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
            return f.valid() ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static void setFrame(Context c, Frame f) {
        Prefs.setStr(c, "geo_frame", String.format(Locale.US, "%.7f,%.7f,%.7f,%.7f", f.north, f.south, f.east, f.west));
    }

    /** A frame around the given points with a margin (fraction of the larger side), kept roughly square on the ground. */
    public static Frame around(List<double[]> latLon, double margin) {
        double n = -90, s = 90, e = -180, w = 180;
        for (double[] p : latLon) {
            n = Math.max(n, p[0]);
            s = Math.min(s, p[0]);
            e = Math.max(e, p[1]);
            w = Math.min(w, p[1]);
        }
        double midLat = (n + s) / 2;
        double kx = Math.cos(Math.toRadians(midLat));
        double hy = Math.max(n - s, 1e-5), hx = Math.max((e - w) * kx, 1e-5);
        double side = Math.max(hy, hx) * (1 + 2 * margin);
        double cy = (n + s) / 2, cx = (e + w) / 2;
        return new Frame(cy + side / 2, cy - side / 2, cx + side / 2 / kx, cx - side / 2 / kx);
    }

    public static String ringToGeo(List<double[]> ring) {
        StringBuilder b = new StringBuilder();
        for (double[] p : ring) b.append(b.length() > 0 ? ";" : "").append(String.format(Locale.US, "%.7f,%.7f", p[0], p[1]));
        return b.toString();
    }

    public static List<double[]> parseGeo(String geo) {
        List<double[]> out = new ArrayList<>();
        if (geo == null || geo.isEmpty()) return out;
        for (String pt : geo.split(";")) {
            String[] ll = pt.split(",");
            out.add(new double[]{Double.parseDouble(ll[0]), Double.parseDouble(ll[1])});
        }
        return out;
    }

    /** Normalised drawing polygon for a WGS-84 ring inside a frame. */
    public static String toPolygon(Frame f, List<double[]> ring) {
        StringBuilder b = new StringBuilder();
        for (double[] p : ring)
            b.append(b.length() > 0 ? ";" : "").append(String.format(Locale.US, "%.4f,%.4f", f.x(p[1]), f.y(p[0])));
        return b.toString();
    }

    public static double areaM2(List<double[]> ring) {
        double[] lat = new double[ring.size()], lon = new double[ring.size()];
        for (int i = 0; i < ring.size(); i++) {
            lat[i] = ring.get(i)[0];
            lon[i] = ring.get(i)[1];
        }
        return ImageMeasure.polygonAreaM2(lat, lon);
    }

    /** Re-projects every georeferenced field into the current frame (after the frame changes). */
    public static int reproject(Context c) {
        Frame f = frame(c);
        if (f == null) return 0;
        Db db = Db.get(c);
        int n = 0;
        for (Row r : db.rows("SELECT id, geo FROM fields WHERE geo IS NOT NULL AND geo!=''")) {
            db.exec("UPDATE fields SET polygon=? WHERE id=?", toPolygon(f, parseGeo(r.s("geo"))), r.s("id"));
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ GeoJSON

    /** One polygon feature read from GeoJSON. */
    public static final class Feature {
        public String id, name, crop, variety;
        public int rev = 1;
        public List<double[]> ring = new ArrayList<>(); // lat, lon
        public JSONObject properties = new JSONObject();
    }

    /** Reads Polygon / MultiPolygon features (outer ring only) from a FeatureCollection, Feature or bare geometry. */
    public static List<Feature> readGeoJson(JSONObject root) throws Exception {
        List<Feature> out = new ArrayList<>();
        String type = root.optString("type");
        if ("FeatureCollection".equals(type)) {
            JSONArray fs = root.getJSONArray("features");
            for (int i = 0; i < fs.length(); i++) addFeature(out, fs.getJSONObject(i), i);
        } else if ("Feature".equals(type)) addFeature(out, root, 0);
        else {
            JSONObject f = new JSONObject();
            f.put("type", "Feature");
            f.put("geometry", root);
            f.put("properties", new JSONObject());
            addFeature(out, f, 0);
        }
        return out;
    }

    private static void addFeature(List<Feature> out, JSONObject f, int index) throws Exception {
        JSONObject g = f.optJSONObject("geometry");
        if (g == null) return;
        JSONArray rings;
        switch (g.optString("type")) {
            case "Polygon": rings = g.getJSONArray("coordinates"); break;
            case "MultiPolygon": rings = g.getJSONArray("coordinates").getJSONArray(0); break;
            default: return; // points and lines are not field boundaries
        }
        JSONArray outer = rings.getJSONArray(0);
        Feature ft = new Feature();
        for (int i = 0; i < outer.length(); i++) {
            JSONArray pt = outer.getJSONArray(i);
            double lon = pt.getDouble(0), lat = pt.getDouble(1);
            if (Math.abs(lat) > 90 || Math.abs(lon) > 180) throw new Exception("Coordinate out of range in feature " + (index + 1));
            ft.ring.add(new double[]{lat, lon});
        }
        // GeoJSON rings repeat the first point at the end
        if (ft.ring.size() > 1) {
            double[] a = ft.ring.get(0), b = ft.ring.get(ft.ring.size() - 1);
            if (a[0] == b[0] && a[1] == b[1]) ft.ring.remove(ft.ring.size() - 1);
        }
        if (ft.ring.size() < 3) throw new Exception("Feature " + (index + 1) + " has fewer than 3 points.");
        JSONObject p = f.optJSONObject("properties");
        if (p == null) p = new JSONObject();
        ft.properties = p;
        ft.id = firstNonEmpty(p.optString("id"), p.optString("field_id"), f.optString("id"), String.format(Locale.US, "G-%02d", index + 1));
        ft.name = firstNonEmpty(p.optString("name"), ft.id);
        ft.crop = firstNonEmpty(p.optString("crop"), "Unassigned");
        ft.variety = p.optString("variety", "");
        ft.rev = p.optInt("rev", 1);
        out.add(ft);
    }

    private static String firstNonEmpty(String... s) {
        for (String x : s) if (x != null && !x.trim().isEmpty() && !"null".equals(x)) return x.trim();
        return "";
    }

    /** Exports georeferenced fields as a GeoJSON FeatureCollection. */
    public static JSONObject exportFields(Context c) throws Exception {
        JSONObject fc = new JSONObject();
        fc.put("type", "FeatureCollection");
        JSONArray fs = new JSONArray();
        for (Row r : Db.get(c).rows("SELECT * FROM fields WHERE geo IS NOT NULL AND geo!='' ORDER BY id")) {
            List<double[]> ring = parseGeo(r.s("geo"));
            if (ring.size() < 3) continue;
            JSONArray coords = new JSONArray();
            for (double[] p : ring) coords.put(new JSONArray().put(p[1]).put(p[0]));
            coords.put(new JSONArray().put(ring.get(0)[1]).put(ring.get(0)[0]));
            JSONObject g = new JSONObject();
            g.put("type", "Polygon");
            g.put("coordinates", new JSONArray().put(coords));
            JSONObject props = new JSONObject();
            props.put("id", r.s("id"));
            props.put("name", r.s("name"));
            props.put("crop", r.s("crop"));
            props.put("variety", r.s("variety"));
            props.put("area_ha", r.d("area"));
            props.put("rev", r.i("rev"));
            props.put("updated", r.s("updated"));
            JSONObject f = new JSONObject();
            f.put("type", "Feature");
            f.put("geometry", g);
            f.put("properties", props);
            fs.put(f);
        }
        fc.put("features", fs);
        return fc;
    }

    // ------------------------------------------------------------------ slippy-map tiles

    public static double tileLon(int x, int z) { return x / Math.pow(2, z) * 360.0 - 180; }

    public static double tileLat(int y, int z) {
        double n = Math.PI - 2.0 * Math.PI * y / Math.pow(2, z);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }
}
