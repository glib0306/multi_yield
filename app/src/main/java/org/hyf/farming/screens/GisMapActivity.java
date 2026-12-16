package org.hyf.farming.screens;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Geo;
import org.hyf.farming.data.Agro;
import org.hyf.farming.data.Row;
import org.hyf.farming.measure.ImageMeasure;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Docs;
import org.hyf.farming.ui.Photos;
import org.hyf.farming.ui.Ui;
import org.hyf.farming.ui.widget.FieldMapView;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * GIS-01 offline farm map and MEAS-04 land area from GPS polygons. GPS works without network;
 * no map tiles or network location are requested.
 */
public class GisMapActivity extends BaseActivity {
    private static final int REQ_LOC = 7;
    private boolean labels = true, terrain = true, water = true, roads = true, pins = true, base = true;
    private String selected;
    private final List<double[]> points = new ArrayList<>(); // lat, lon, accuracy
    private boolean waiting;

    @Override protected String screenTitle() { return "GIS Farm Map"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_aerial; }
    @Override protected String screenSubtitle() { return "Fields, layers and GPS survey (offline)"; }
    @Override protected String screenIcon() { return "🗺️"; }
    @Override protected String[] tabs() { return new String[]{"🗺️ Map", "📍 GPS Survey", "🗂️ Layers"}; }

    public static int cropColor(String crop) {
        switch (crop == null ? "" : crop) {
            case "Rice": return 0xFF8BC34A;
            case "Maize": return 0xFFC0CA33;
            case "Soybean": return 0xFFFDD835;
            case "Vegetable": return 0xFF66BB6A;
            case "Wheat": return 0xFFFFCA28;
            case "Fallow": return 0xFFA1887F;
            default: return 0xFF9CCC65;
        }
    }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case 1: gps(c); break;
            case 2: layers(c); break;
            default: map(c);
        }
    }

    private FieldMapView mapView(int h) {
        FieldMapView map = new FieldMapView(this, h);
        map.showLabels = labels;
        map.showTerrain = terrain;
        map.showWater = water;
        map.showRoads = roads;
        for (Row f : db.rows("SELECT * FROM fields ORDER BY id"))
            map.addShape(new FieldMapView.Shape(f.s("id"), f.s("crop") + " " + f.s("id"), Ui.fmt(f.d("area")) + " ha",
                    FieldMapView.parse(f.s("polygon")), cropColor(f.s("crop"))));
        if (base) loadBase(map);
        if (pins) for (Row s : db.rows("SELECT * FROM sensors"))
            map.addPin(new FieldMapView.Pin(s.s("id"), (float) s.d("x"), (float) s.d("y"), SensorsActivity.online(s) ? 0xFF1A73E8 : Ui.RED));
        return map;
    }

    private void map(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🗺️", "Farm map · tap a field", null, null);
        FieldMapView map = mapView(Ui.wide(this) ? 420 : 320);
        map.select(selected);
        map.setOnShape(id -> {
            selected = id;
            refresh();
        });
        card.addView(map);
        Geo.Frame fr = Geo.frame(this);
        card.addView(Ui.muted(this, map.hasBase() ? "Offline base map · " + fr.describe()
                : fr != null ? "Georeferenced frame · " + fr.describe() + ". Add a base map image or a .hyfmap package to show imagery."
                : "Schematic offline map. Survey a field with GPS or import GeoJSON to georeference it; .hyfmap packages add offline imagery."));
        card.addView(Ui.buttonRow(this,
                Ui.outline(this, "📥 GeoJSON", v -> importGeoJson()),
                Ui.outline(this, "📤 GeoJSON", v -> exportGeoJson()),
                Ui.outline(this, "🖼️ Base map", v -> importBaseImage())));
        List<View> leg = list();
        for (String crop : new String[]{"Rice", "Maize", "Soybean", "Vegetable", "Fallow"})
            leg.add(Ui.chip(this, crop, cropColor(crop), 0xFF1B2B22));
        card.addView(Ui.strip(this, leg));

        Row f = selected == null ? null : db.row("SELECT * FROM fields WHERE id=?", selected);
        LinearLayout info = Ui.section(c, "ℹ️", "Field Information", null, null);
        if (f == null) info.addView(Ui.muted(this, "Tap a field on the map."));
        else {
            info.addView(Ui.text(this, f.s("crop") + " Field (" + f.s("id") + ")", 16, Ui.pal.primaryDark, true));
            info.addView(Ui.kv(this, "Area", Ui.fmt(f.d("area")) + " ha"));
            info.addView(Ui.kv(this, "Crop / variety", f.s("crop") + " / " + f.s("variety")));
            if (!f.s("planting_date").isEmpty()) {
                Agro.Stages st = Agro.stages(f.s("crop"));
                long dap = Dates.daysSince(f.s("planting_date"));
                info.addView(Ui.kv(this, "Status", st.names[st.index(dap)] + " (day " + dap + ", estimated)"));
            } else info.addView(Ui.kv(this, "Status", f.s("stage")));
            Row y = db.row("SELECT value, unit, created FROM measurements WHERE field_id=? AND type='Yield estimate' ORDER BY id DESC LIMIT 1", f.s("id"));
            info.addView(Ui.kv(this, "Est. yield", y == null ? "No yield estimate recorded" : Ui.fmt(y.d("value")) + " " + y.s("unit")));
            info.addView(Ui.buttonRow(this, Ui.outline(this, "Crop diary", v -> startActivity(new android.content.Intent(this, CropDiaryActivity.class).putExtra("field", f.s("id"))))));
        }
    }

    private void layers(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🗂️", "Map Layers", null, null);
        Object[][] items = {
                {"Fields (plots) & labels", labels}, {"Terrain / vegetation", terrain}, {"Water & irrigation", water},
                {"Roads & paths", roads}, {"Sensors (IoT)", pins}};
        for (int i = 0; i < items.length; i++) {
            final int k = i;
            boolean on = (Boolean) items[i][1];
            card.addView(Ui.listRow(this, on ? "☑️" : "⬜", (String) items[i][0], null, null, v -> {
                switch (k) {
                    case 0: labels = !labels; break;
                    case 1: terrain = !terrain; break;
                    case 2: water = !water; break;
                    case 3: roads = !roads; break;
                    default: pins = !pins;
                }
                refresh();
            }));
        }
        card.addView(Ui.listRow(this, base ? "☑️" : "⬜", "Offline base maps", "Imagery from .hyfmap packages or your own georeferenced images", null, v -> {
            base = !base;
            refresh();
        }));
        card.addView(Ui.listRow(this, "⬜", "Analysis (NDVI)", "Needs red + near-infrared imagery (MEAS-05); not available from RGB.", null, null));
        List<Row> layers = db.rows("SELECT * FROM map_layers ORDER BY imported DESC");
        if (!layers.isEmpty()) {
            LinearLayout bl = Ui.section(c, "🗺️", "Base map layers", null, null);
            for (Row l : layers) {
                boolean vis = l.b("visible");
                bl.addView(Ui.listRow(this, vis ? "☑️" : "⬜", l.s("name"), l.s("kind") + (l.i("zoom") > 0 ? " z" + l.s("zoom") : "")
                                + String.format(Locale.US, " · N %.4f S %.4f E %.4f W %.4f", l.d("north"), l.d("south"), l.d("east"), l.d("west")), "Remove",
                        v -> {
                            db.exec("UPDATE map_layers SET visible=? WHERE id=?", vis ? 0 : 1, l.s("id"));
                            refresh();
                        }));
                bl.addView(Ui.buttonRow(this, Ui.outline(this, "Remove " + l.s("name"), v -> Ui.dialog(this, "Remove base map?")
                        .setMessage(l.s("name") + " will be deleted from this device. Field boundaries are kept.")
                        .setPositiveButton("Remove", (d, w) -> {
                            org.hyf.farming.core.Packages.deleteTree(new java.io.File(l.s("dir")));
                            db.exec("DELETE FROM map_layers WHERE id=?", l.s("id"));
                            db.audit("map.remove", l.s("id"));
                            refresh();
                        }).setNegativeButton("Cancel", null).show())));
            }
        }
        LinearLayout prev = Ui.section(c, "👁️", "Preview", null, null);
        prev.addView(mapView(240));
    }

    // ------------------------------------------------------------------ GPS survey

    private void gps(LinearLayout c) {
        LinearLayout card = Ui.section(c, "📍", "GPS boundary survey", null, null);
        card.addView(Ui.body(this, "Walk the field boundary and add a point at each corner, at least 3. Satellite GPS works without internet. "
                + "Wait until accuracy is under about 10 m."));
        boolean perm = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!perm) {
            card.addView(Ui.button(this, "Allow location access", Ui.pal.primary, v ->
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC)));
            return;
        }
        card.addView(Ui.buttonRow(this,
                Ui.button(this, waiting ? "Waiting for GPS fix…" : "➕ Add current point", Ui.pal.primary, v -> addPoint()),
                Ui.outline(this, "Undo", v -> {
                    if (!points.isEmpty()) points.remove(points.size() - 1);
                    refresh();
                }),
                Ui.outline(this, "Clear", v -> {
                    points.clear();
                    refresh();
                })));
        if (!points.isEmpty())
            card.addView(Ui.outline(this, "📍 Save last point as a field observation", v -> savePoint(points.get(points.size() - 1))));
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            rows.add(new String[]{String.valueOf(i + 1), String.format(Locale.US, "%.6f", p[0]), String.format(Locale.US, "%.6f", p[1]), "±" + Ui.fmt(p[2]) + " m"});
        }
        card.addView(Ui.table(this, new String[]{"#", "Lat", "Lon", "Accuracy"}, rows, new float[]{0.4f, 1.3f, 1.3f, 1f}, null));
        if (points.size() >= 3) {
            double[] lat = new double[points.size()], lon = new double[points.size()];
            double worst = 0;
            for (int i = 0; i < points.size(); i++) {
                lat[i] = points.get(i)[0];
                lon[i] = points.get(i)[1];
                worst = Math.max(worst, points.get(i)[2]);
            }
            double m2 = ImageMeasure.polygonAreaM2(lat, lon);
            double perim = 0;
            float[] d = new float[1];
            for (int i = 0; i < points.size(); i++) {
                int j = (i + 1) % points.size();
                Location.distanceBetween(lat[i], lon[i], lat[j], lon[j], d);
                perim += d[0];
            }
            double unc = perim * worst; // rough: boundary length x position error
            LinearLayout res = Ui.section(c, "📐", "Result", null, null);
            res.addView(Ui.kv(this, "Area", String.format(Locale.US, "%.0f m² (%.3f ha)", m2, m2 / 10000)));
            res.addView(Ui.kv(this, "Perimeter", String.format(Locale.US, "%.0f m", perim)));
            res.addView(Ui.kv(this, "Uncertainty (approx.)", String.format(Locale.US, "± %.0f m²", unc)));
            if (worst > 15) res.addView(Ui.banner(this, "Low GPS accuracy (worst ±" + Ui.fmt(worst) + " m). Consider re-measuring.", Ui.ORANGE));
            res.addView(Ui.button(this, "Save as field", Ui.pal.primary, v -> saveField(lat, lon, m2)));
        }
    }

    private void addPoint() {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            Ui.info(this, "GPS is off", "Turn on location (GPS) in system settings.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        waiting = true;
        refresh();
        //noinspection deprecation
        lm.requestSingleUpdate(LocationManager.GPS_PROVIDER, new LocationListener() {
            @Override
            public void onLocationChanged(Location l) {
                waiting = false;
                points.add(new double[]{l.getLatitude(), l.getLongitude(), l.hasAccuracy() ? l.getAccuracy() : 99});
                refresh();
            }
            @Override public void onStatusChanged(String p, int s, Bundle e) {}
            @Override public void onProviderEnabled(String p) {}
            @Override public void onProviderDisabled(String p) {
                waiting = false;
                refresh();
            }
        }, Looper.getMainLooper());
    }

    private void saveField(double[] lat, double[] lon, double m2) {
        LinearLayout f = Ui.form(this);
        int n = (int) db.num("SELECT COUNT(*) FROM fields") + 1;
        EditText id = Ui.input(this, "Field ID", String.format(Locale.US, "F-%02d", n));
        EditText crop = Ui.input(this, "Crop", "Rice");
        f.addView(id);
        f.addView(crop);
        Ui.dialog(this, "Save surveyed field").setView(f).setPositiveButton("Save", (d, w) -> {
            List<double[]> ring = new ArrayList<>();
            for (int i = 0; i < lat.length; i++) ring.add(new double[]{lat[i], lon[i]});
            String fid = id.getText().toString().trim();
            if (fid.isEmpty() || db.scalar("SELECT 1 FROM fields WHERE id=?", fid) != null) {
                Ui.toast(this, "Choose a new, unique field ID.");
                return;
            }
            Geo.Frame fr = Geo.frame(this);
            boolean inside = fr != null;
            if (fr != null) for (double[] q : ring) inside &= fr.contains(q[0], q[1]);
            if (!inside) {
                // grow the frame to hold every georeferenced field plus this one
                List<double[]> all = new ArrayList<>(ring);
                for (Row g : db.rows("SELECT geo FROM fields WHERE geo IS NOT NULL AND geo!=''")) all.addAll(Geo.parseGeo(g.s("geo")));
                if (fr != null) {
                    all.add(new double[]{fr.north, fr.east});
                    all.add(new double[]{fr.south, fr.west});
                }
                fr = Geo.around(all, fr == null ? 0.6 : 0.05);
                Geo.setFrame(this, fr);
            }
            db.exec("INSERT INTO fields(id, name, area, crop, variety, stage, status, polygon, geo, source, updated) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    fid, fid, Math.round(m2 / 100) / 100.0, crop.getText().toString().trim(), "", "-", "ok", Geo.toPolygon(fr, ring),
                    Geo.ringToGeo(ring), "GPS survey", Dates.now());
            Geo.reproject(this);
            db.exec("INSERT INTO measurements(type, value, unit, method, field_id, source, notes, experimental, created) VALUES(?,?,?,?,?,?,?,0,?)",
                    "Land area", m2 / 10000, "ha", "GPS polygon (" + lat.length + " points, planar approximation)", fid, "GPS", "", Dates.now());
            db.audit("field.gps", fid + " " + Ui.fmt2(m2 / 10000) + " ha");
            points.clear();
            selected = fid;
            selectTab(0);
        }).setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ GPS observation points (GIS-01)

    private void savePoint(double[] pt) {
        String inField = null;
        for (Row f : db.rows("SELECT id, geo FROM fields WHERE geo IS NOT NULL AND geo!=''"))
            if (contains(Geo.parseGeo(f.s("geo")), pt[0], pt[1])) {
                inField = f.s("id");
                break;
            }
        LinearLayout form = Ui.form(this);
        EditText note = Ui.input(this, "Observation (e.g. weed patch, pest damage, waterlogging)", null);
        form.addView(Ui.muted(this, String.format(Locale.US, "%.6f, %.6f (±%.0f m)", pt[0], pt[1], pt[2])
                + (inField == null ? " · outside surveyed fields" : " · inside field " + inField)));
        form.addView(note);
        final String fid = inField;
        Ui.dialog(this, "Save GPS observation").setView(form).setPositiveButton("Save", (d, w) -> {
            db.exec("INSERT INTO measurements(type, value, unit, method, field_id, source, notes, experimental, created) VALUES(?,?,?,?,?,?,?,0,?)",
                    "GPS point", pt[2], "m accuracy", "Satellite GPS", fid == null ? "" : fid,
                    String.format(Locale.US, "GPS %.7f,%.7f", pt[0], pt[1]), note.getText().toString(), Dates.now());
            db.audit("gps.point", (fid == null ? "-" : fid) + String.format(Locale.US, " %.6f,%.6f", pt[0], pt[1]));
            Ui.toast(this, "Observation saved" + (fid == null ? "" : " to " + fid));
        }).setNegativeButton("Cancel", null).show();
    }

    /** Ray-casting point-in-polygon on lat/lon (adequate for field-sized polygons). */
    static boolean contains(List<double[]> ring, double lat, double lon) {
        boolean in = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double[] a = ring.get(i), b = ring.get(j);
            if ((a[0] > lat) != (b[0] > lat) && lon < (b[1] - a[1]) * (lat - a[0]) / (b[0] - a[0]) + a[1]) in = !in;
        }
        return in;
    }

    // ------------------------------------------------------------------ GeoJSON and base maps

    private void importGeoJson() {
        Docs.open(this, (data, name) -> {
            try {
                List<Geo.Feature> fs = Geo.readGeoJson(new JSONObject(new String(data, StandardCharsets.UTF_8)));
                if (fs.isEmpty()) throw new Exception("No polygon features found.");
                Geo.Frame fr = Geo.frame(this);
                List<double[]> all = new ArrayList<>();
                for (Geo.Feature f : fs) all.addAll(f.ring);
                boolean fits = fr != null;
                if (fr != null) for (double[] q : all) fits &= fr.contains(q[0], q[1]);
                if (!fits) {
                    for (Row g : db.rows("SELECT geo FROM fields WHERE geo IS NOT NULL AND geo!=''")) all.addAll(Geo.parseGeo(g.s("geo")));
                    fr = Geo.around(all, 0.12);
                    Geo.setFrame(this, fr);
                }
                if (org.hyf.farming.core.RestorePoints.snapshot(this, "pre_geojson") == null) throw new Exception("Could not create a restore point.");
                int ins = 0, upd = 0, conf = 0, same = 0;
                android.database.sqlite.SQLiteDatabase w = db.getWritableDatabase();
                w.beginTransaction();
                try {
                    for (Geo.Feature f : fs) {
                        switch (org.hyf.farming.core.Packages.upsertField(w, f, fr, "GeoJSON " + name, false)) {
                            case 0: ins++; break;
                            case 1: upd++; break;
                            case 3: same++; break;
                            default: conf++;
                        }
                    }
                    w.setTransactionSuccessful();
                } finally {
                    w.endTransaction();
                }
                Geo.reproject(this);
                db.audit("geojson.import", name + " +" + ins + " ~" + upd + " !" + conf);
                Ui.info(this, "GeoJSON imported", ins + " new field(s), " + upd + " updated, " + same + " unchanged."
                        + (conf > 0 ? "\n\n" + conf + " field(s) already exist with the same or a newer revision and were kept. "
                        + "Raise \"rev\" in the file to replace them." : "") + "\n\nA restore point was created.");
                refresh();
            } catch (Exception e) {
                Ui.info(this, "GeoJSON rejected", name + "\n\n" + e.getMessage() + "\n\nNothing was changed.");
            }
        });
    }

    private void exportGeoJson() {
        try {
            JSONObject fc = Geo.exportFields(this);
            int n = fc.getJSONArray("features").length();
            if (n == 0) {
                Ui.info(this, "Nothing to export", "No field has a surveyed or imported boundary yet. Use GPS Survey or import GeoJSON first.");
                return;
            }
            Docs.save(this, "HYF_fields_" + Dates.today() + ".geojson", "application/geo+json", fc.toString(2).getBytes(StandardCharsets.UTF_8),
                    uri -> {
                        db.audit("geojson.export", n + " fields");
                        Ui.toast(this, n + " field(s) exported");
                    });
        } catch (Exception e) {
            Ui.info(this, "Export failed", String.valueOf(e.getMessage()));
        }
    }

    /** Adds a georeferenced image (exported from desktop GIS or a scanned map) as an offline base layer. */
    private void importBaseImage() {
        Photos.pick(this, (bmp, path) -> {
            if (bmp == null) return;
            Geo.Frame fr = Geo.frame(this);
            LinearLayout f = Ui.form(this);
            f.addView(Ui.muted(this, "Enter the image's edges in decimal degrees (WGS-84). Values from your GIS export or the map sheet corners."));
            EditText name = Ui.input(this, "Layer name", "Farm image " + Dates.today());
            EditText n = Ui.number(this, "North (latitude of top edge)", fr == null ? "" : String.format(Locale.US, "%.6f", fr.north));
            EditText so = Ui.number(this, "South (latitude of bottom edge)", fr == null ? "" : String.format(Locale.US, "%.6f", fr.south));
            EditText e = Ui.number(this, "East (longitude of right edge)", fr == null ? "" : String.format(Locale.US, "%.6f", fr.east));
            EditText wv = Ui.number(this, "West (longitude of left edge)", fr == null ? "" : String.format(Locale.US, "%.6f", fr.west));
            for (EditText x : new EditText[]{n, so, e, wv})
                x.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
            f.addView(name);
            f.addView(n);
            f.addView(so);
            f.addView(e);
            f.addView(wv);
            Ui.dialog(this, "Georeference base map").setView(f).setPositiveButton("Add", (d, w) -> {
                try {
                    Geo.Frame b = new Geo.Frame(Double.parseDouble(n.getText().toString()), Double.parseDouble(so.getText().toString()),
                            Double.parseDouble(e.getText().toString()), Double.parseDouble(wv.getText().toString()));
                    if (!b.valid()) throw new Exception("North must be above south and east right of west, within ±90° / ±180°.");
                    if ((b.north - b.south) > 1 || (b.east - b.west) > 1) throw new Exception("The image covers more than 1°; use a farm-scale image.");
                    String id = "user_" + System.currentTimeMillis();
                    java.io.File dir = org.hyf.farming.core.Packages.contentDir(this, "maps", id);
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, "base.jpg"))) {
                        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, o);
                    }
                    db.exec("INSERT INTO map_layers(id, name, kind, dir, north, south, east, west, zoom, package_id, imported, visible) VALUES(?,?,?,?,?,?,?,?,?,?,?,1)",
                            id, name.getText().toString(), "image", dir.getAbsolutePath(), b.north, b.south, b.east, b.west, 0, "", Dates.now());
                    if (Geo.frame(this) == null) {
                        Geo.setFrame(this, b);
                        Geo.reproject(this);
                    }
                    db.audit("map.add", id);
                    base = true;
                    refresh();
                } catch (Exception ex) {
                    Ui.info(this, "Base map not added", String.valueOf(ex.getMessage()));
                }
            }).setNegativeButton("Cancel", null).show();
        });
    }

    private static final android.util.LruCache<String, android.graphics.Bitmap> BASE_CACHE =
            new android.util.LruCache<String, android.graphics.Bitmap>(24 * 1024 * 1024) {
                @Override protected int sizeOf(String k, android.graphics.Bitmap b) { return b.getByteCount(); }
            };

    private static android.graphics.Bitmap decodeBase(java.io.File f, int maxSide) {
        String key = f.getAbsolutePath() + "@" + maxSide;
        android.graphics.Bitmap b = BASE_CACHE.get(key);
        if (b != null) return b;
        b = Photos.decodeFile(f, maxSide);
        if (b != null) BASE_CACHE.put(key, b);
        return b;
    }

    /** Draws visible offline base layers into the current frame. Tiles are slippy-map z/x/y images from .hyfmap packages. */
    private void loadBase(FieldMapView map) {
        Geo.Frame fr = Geo.frame(this);
        if (fr == null) return;
        for (Row l : db.rows("SELECT * FROM map_layers WHERE visible=1 ORDER BY imported")) {
            java.io.File dir = new java.io.File(l.s("dir"));
            if ("image".equals(l.s("kind"))) {
                java.io.File img = null;
                java.io.File[] fs = dir.listFiles();
                if (fs != null) for (java.io.File x : fs) if (x.isFile() && x.getName().matches("(?i).*\\.(png|jpe?g|webp)$")) img = x;
                if (img == null) continue;
                map.addBase(decodeBase(img, 2048), new android.graphics.RectF(fr.x(l.d("west")), fr.y(l.d("north")), fr.x(l.d("east")), fr.y(l.d("south"))));
            } else if ("tiles".equals(l.s("kind"))) {
                int z = l.i("zoom");
                java.io.File[] xs = new java.io.File(dir, "tiles/" + z).listFiles();
                if (xs == null) continue;
                for (java.io.File xd : xs) {
                    java.io.File[] ys = xd.listFiles();
                    if (ys == null) continue;
                    int x = Integer.parseInt(xd.getName());
                    for (java.io.File yf : ys) {
                        int y = Integer.parseInt(yf.getName().replaceAll("\\..*$", ""));
                        map.addBase(decodeBase(yf, 512), new android.graphics.RectF(fr.x(Geo.tileLon(x, z)), fr.y(Geo.tileLat(y, z)),
                                fr.x(Geo.tileLon(x + 1, z)), fr.y(Geo.tileLat(y + 1, z))));
                    }
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        refresh();
    }
}
