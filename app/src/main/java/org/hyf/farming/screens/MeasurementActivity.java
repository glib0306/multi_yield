package org.hyf.farming.screens;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.core.Dates;
import org.hyf.farming.data.Agro;
import org.hyf.farming.data.Row;
import org.hyf.farming.measure.ImageMeasure;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Photos;
import org.hyf.farming.ui.Ui;
import org.hyf.farming.ui.widget.ImageRegionView;
import org.hyf.farming.ui.widget.LineChartView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** MEAS-01..MEAS-05 and HW-02: field readings, image measurements and saved records. */
public class MeasurementActivity extends BaseActivity {
    public static final int TAB_FIELD = 0, TAB_IMAGE = 1, TAB_RECORDS = 2;
    private static final String[] METHODS = {"Colour indices", "Leaf area", "Grain count", "Length / height"};

    private String sensor = "S-01";
    private Bitmap bmp;
    private String bmpPath;
    private int method = 0;
    private String fieldId = "F-01";
    private String widthCm = "";
    private String refCm = "";
    private Rect refRect;          // calibration reference in bitmap pixels (MEAS-04)
    private double refPxPerCm = 0;
    private android.hardware.SensorManager sensors;
    private android.hardware.Sensor lightSensor;
    private TextView luxView;
    private float lastLux = -1;
    private final android.hardware.SensorEventListener luxListener = new android.hardware.SensorEventListener() {
        @Override public void onSensorChanged(android.hardware.SensorEvent e) {
            lastLux = e.values[0];
            if (luxView != null) luxView.setText(String.format(Locale.US, "%,.0f lux", lastLux));
        }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) {}
    };
    private ImageRegionView regionView;
    private LinearLayout resultBox;
    private final List<Object[]> pendingResults = new ArrayList<>(); // type, value, unit, method

    @Override protected String screenTitle() { return "Measurement"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_measure; }
    @Override protected String screenSubtitle() { return "Field Data, Crop Monitoring and Analysis"; }
    @Override protected String screenIcon() { return "📏"; }
    @Override protected String navKey() { return "measure"; }
    @Override protected String[] tabs() { return new String[]{"🌱 Field Measurement", "📷 Image Measurement", "📒 Records"}; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b == null && getIntent().getBooleanExtra("capture", false)) Photos.capture(this, this::gotImage);
    }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case TAB_IMAGE: image(c); break;
            case TAB_RECORDS: records(c); break;
            default: field(c);
        }
    }

    // ------------------------------------------------------------------ field

    private void field(LinearLayout c) {
        List<View> chips = list();
        for (Row s : db.rows("SELECT id, location FROM sensors ORDER BY id"))
            chips.add(Ui.toggle(this, s.s("id") + " · " + s.s("location"), s.s("id").equals(sensor), v -> { sensor = s.s("id"); refresh(); }));
        c.addView(Ui.strip(this, chips));

        Row r = Agro.latest(db, sensor);
        LinearLayout cur = Ui.section(c, "📊", "Current Field Readings · " + sensor, null, null);
        if (r == null) cur.addView(Ui.muted(this, "No readings for this sensor."));
        else {
            cur.addView(Ui.muted(this, "Last reading " + r.s("ts") + " · source: " + r.s("source")));
            List<View> t = list();
            t.add(Ui.stat(this, "🌡️", Ui.fmt(r.d("temperature")) + " °C", "Temperature", Ui.RED));
            t.add(Ui.stat(this, "💧", Ui.fmt(r.d("humidity")) + " %RH", "Humidity", Ui.BLUE));
            t.add(Ui.stat(this, "☀️", String.format(Locale.US, "%,.0f lux", r.d("light")), "Light Intensity", Ui.GOLD));
            t.add(Ui.stat(this, "☁️", Ui.fmt(r.d("co2")) + " ppm", "CO₂", Ui.TEAL));
            t.add(Ui.stat(this, "🪴", Ui.fmt(r.d("soil_moisture")) + " %", "Soil Moisture", Ui.BROWN));
            t.add(Ui.stat(this, "🧪", Ui.fmt(r.d("ph")), "Soil pH", Ui.PURPLE));
            t.add(Ui.stat(this, "⚡", Ui.fmt2(r.d("ec")) + " mS/cm", "Soil EC", Ui.BLUE));
            t.add(Ui.stat(this, "🌬️", Ui.fmt(r.d("wind")) + " m/s", "Wind Speed", Ui.TEAL));
            cur.addView(Ui.grid(this, t, Ui.cols(this, 4, 2)));
        }

        lightCard(c);

        LinearLayout net = Ui.section(c, "📡", "Sensor Network", "Open Sensors", v -> open(SensorsActivity.class));
        List<String[]> rows = new ArrayList<>();
        for (Row s : db.rows("SELECT * FROM sensors ORDER BY id"))
            rows.add(new String[]{s.s("id"), s.s("location"), SensorsActivity.online(s) ? "● Online" : "○ Offline", s.s("battery") + "%"});
        net.addView(Ui.table(this, new String[]{"Node", "Location", "Status", "Battery"}, rows, null, null));

        LinearLayout crop = Ui.section(c, "🌱", "Crop Growth Measurement · latest records", null, null);
        boolean any = false;
        for (String type : new String[]{"Plant height", "Leaf count", "Leaf area", "Canopy cover", "DGCI", "Greenness"}) {
            Row m = db.row("SELECT * FROM measurements WHERE type=? ORDER BY id DESC LIMIT 1", type);
            if (m == null) continue;
            any = true;
            crop.addView(Ui.kv(this, type + (m.b("experimental") ? " ⚗" : ""), Ui.fmt2(m.d("value")) + " " + m.s("unit") + "  · " + m.s("created")));
        }
        if (!any) crop.addView(Ui.muted(this, "No crop measurements yet. Use Take Measurement or Image Measurement."));

        List<Row> d = Agro.daily(db, sensor, 7);
        LinearLayout tr = Ui.section(c, "📈", "Trend Analysis (last 7 days, daily mean)", null, null);
        String[] x = new String[d.size()];
        double[] t = new double[d.size()], h = new double[d.size()], sm = new double[d.size()];
        for (int i = 0; i < d.size(); i++) {
            x[i] = Dates.shortDate(d.get(i).s("day"));
            t[i] = d.get(i).d("temperature");
            h[i] = d.get(i).d("humidity");
            sm[i] = d.get(i).d("soil_moisture");
        }
        tr.addView(new LineChartView(this, x, 15, 40, 0, 100)
                .add(new LineChartView.Series("Temperature (°C)", t, Ui.RED, false, false))
                .add(new LineChartView.Series("Humidity (%)", h, Ui.BLUE, true, false))
                .add(new LineChartView.Series("Soil moisture (%)", sm, Ui.pal.primary, true, false)));

        c.addView(Ui.buttonRow(this,
                Ui.button(this, "📝 Take Measurement", Ui.pal.primary, v -> manualDialog()),
                Ui.outline(this, "📥 Import", v -> open(DataExchangeActivity.class, DataExchangeActivity.TAB_IMPORT)),
                Ui.outline(this, "📤 Export", v -> open(DataExchangeActivity.class, DataExchangeActivity.TAB_EXPORT))));
        c.addView(Ui.buttonRow(this, Ui.outline(this, "⚙️ Calibrate Sensor", v -> SensorsActivity.calibrate(this, db, sensor, this::refresh))));
    }

    // ------------------------------------------------------------------ MEAS-04 light intensity from the phone's light sensor

    private void lightCard(LinearLayout c) {
        LinearLayout card = Ui.section(c, "☀️", "Light intensity · phone sensor", null, null);
        if (sensors == null) sensors = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        lightSensor = sensors == null ? null : sensors.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT);
        if (lightSensor == null) {
            card.addView(Ui.muted(this, "This device has no ambient light sensor. Use a sensor node or a handheld lux meter (Take Measurement)."));
            luxView = null;
            return;
        }
        LinearLayout row = Ui.hbox(this);
        luxView = Ui.text(this, lastLux < 0 ? "Reading…" : String.format(Locale.US, "%,.0f lux", lastLux), 26, Ui.pal.primaryDark, true);
        row.addView(luxView, Ui.weight(1));
        row.addView(Ui.button(this, "💾 Save", Ui.pal.primary, v -> {
            if (lastLux < 0) {
                Ui.toast(this, "No reading yet.");
                return;
            }
            db.exec("INSERT INTO measurements(type, value, unit, method, field_id, source, notes, experimental, created) VALUES(?,?,?,?,?,?,?,1,?)",
                    "Light intensity", lastLux, "lux", "Phone ambient light sensor (" + lightSensor.getName() + ", max " + Ui.fmt(lightSensor.getMaximumRange()) + " lux)",
                    fieldId, "Device sensor", "", Dates.now());
            db.audit("measure.light", String.valueOf(lastLux));
            Ui.toast(this, "Saved " + Math.round(lastLux) + " lux");
        }));
        card.addView(row);
        card.addView(Ui.muted(this, "Hold the phone level with the sensor (near the front camera) facing the sky, unshaded. "
                + "Phone sensors are not calibrated: typical error ±20%, and readings above " + Ui.fmt(lightSensor.getMaximumRange()) + " lux saturate."));
        startLux();
    }

    private void startLux() {
        if (sensors != null && lightSensor != null)
            sensors.registerListener(luxListener, lightSensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensors != null) sensors.unregisterListener(luxListener);
    }

    private void manualDialog() {
        String[] types = {"Plant height", "Leaf count", "Leaf area", "Canopy cover", "Soil moisture", "Soil pH", "Light intensity", "Distance", "Other"};
        String[] units = {"cm", "leaves", "cm²", "%", "%", "pH", "lux", "m", ""};
        LinearLayout f = Ui.form(this);
        final int[] sel = {0};
        TextView type = Ui.text(this, "Type: " + types[0] + "  ▾", 15, Ui.pal.text, true);
        type.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        EditText unit = Ui.input(this, "Unit", units[0]);
        type.setOnClickListener(v -> Ui.dialog(this, "Type").setItems(types, (d, w) -> {
            sel[0] = w;
            type.setText("Type: " + types[w] + "  ▾");
            unit.setText(units[w]);
        }).show());
        EditText val = Ui.number(this, "Value", null);
        EditText fld = Ui.input(this, "Field ID", fieldId);
        EditText method = Ui.input(this, "Method / instrument (e.g. ruler, SPAD meter)", "Manual");
        EditText notes = Ui.input(this, "Notes", null);
        for (View v : new View[]{type, val, unit, fld, method, notes}) f.addView(v);
        Ui.dialog(this, "Record measurement").setView(f).setPositiveButton("Save", (d, w) -> {
            try {
                double value = Double.parseDouble(val.getText().toString());
                db.exec("INSERT INTO measurements(type, value, unit, method, field_id, source, notes, experimental, created) VALUES(?,?,?,?,?,?,?,0,?)",
                        types[sel[0]], value, unit.getText().toString(), method.getText().toString(), fld.getText().toString(),
                        "Manual entry", notes.getText().toString(), Dates.now());
                refresh();
            } catch (NumberFormatException e) {
                Ui.toast(this, "Enter a numeric value.");
            }
        }).setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ image

    private void gotImage(Bitmap b, String path) {
        refRect = null;
        refPxPerCm = 0;
        bmp = b;
        bmpPath = path;
        pendingResults.clear();
        if (tab != TAB_IMAGE) selectTab(TAB_IMAGE);
        else refresh();
    }

    private void image(LinearLayout c) {
        c.addView(Ui.banner(this, "⚗ Experimental methods: results are not validated for your crop, lighting and device. "
                + "RGB indices are not NDVI, which needs a near-infrared sensor. Nitrogen status needs crop-specific calibration.", Ui.ORANGE));
        LinearLayout card = Ui.section(c, "📷", "Measurement Studio", null, null);
        card.addView(Ui.buttonRow(this,
                Ui.button(this, "📷 Capture", Ui.pal.primary, v -> Photos.capture(this, this::gotImage)),
                Ui.outline(this, "🖼️ Choose image", v -> Photos.pick(this, this::gotImage))));
        regionView = new ImageRegionView(this);
        if (bmp != null) regionView.setBitmap(bmp);
        card.addView(regionView);
        card.addView(Ui.muted(this, bmp == null ? "" : "Image " + bmp.getWidth() + " × " + bmp.getHeight()
                + " px. Drag on the image to select the region to measure; otherwise the whole image is used."));

        List<View> m = list();
        for (int i = 0; i < METHODS.length; i++) {
            final int k = i;
            m.add(Ui.toggle(this, METHODS[i], method == i, v -> { method = k; pendingResults.clear(); refresh(); }));
        }
        card.addView(Ui.strip(this, m));
        EditText width = null;
        if (method == 1) {
            width = Ui.number(this, "Calibration: real width of the selected region (cm) *", widthCm);
            card.addView(width);
            card.addView(Ui.muted(this, "Place a ruler or reference card in the photo, select a region whose width you know, and enter it."));
        }
        EditText refLen = null;
        if (method == 3) {
            refLen = Ui.number(this, "Reference object length (cm) *", refCm);
            card.addView(refLen);
            final EditText rl = refLen;
            card.addView(Ui.buttonRow(this, Ui.outline(this, "📐 Set selection as reference", v -> setReference(rl.getText().toString()))));
            card.addView(Ui.muted(this, refPxPerCm > 0
                    ? String.format(Locale.US, "Reference set: %.1f px/cm (orange box). Now select the object to measure and tap Analyse.", refPxPerCm)
                    : "1. Put a ruler or card of known length in the photo, in the same plane as the object. 2. Select it and set it as the reference. "
                    + "3. Select the plant or object and tap Analyse."));
            if (refRect != null) regionView.setReference(refRect);
        }
        EditText fld = Ui.input(this, "Field ID", fieldId);
        card.addView(fld);
        final EditText w = width;
        card.addView(Ui.button(this, "Analyse", Ui.pal.primaryDark, v -> {
            if (w != null) widthCm = w.getText().toString();
            fieldId = fld.getText().toString().trim();
            analyse();
        }));
        resultBox = Ui.vbox(this);
        card.addView(resultBox);
    }

    private void analyse() {
        resultBox.removeAllViews();
        pendingResults.clear();
        if (bmp == null) {
            Ui.toast(this, "Capture or choose an image first.");
            return;
        }
        Rect r = regionView.region();
        String src = "Image " + (bmpPath == null ? "(unsaved)" : bmpPath.substring(bmpPath.lastIndexOf('/') + 1)) + " region " + r.width() + "x" + r.height() + " px";
        resultBox.addView(Ui.divider(this));
        if (method == 0) {
            ImageMeasure.ColorResult cr = ImageMeasure.colors(bmp, r);
            if (cr.plantPixels < 20) {
                resultBox.addView(Ui.banner(this, "Too few green plant pixels in the region (" + cr.plantPixels + "). Select a region on the leaf or canopy.", Ui.RED));
                return;
            }
            result("DGCI", cr.dgci, "index 0-1", "Dark green colour index from HSB of mean leaf colour");
            result("Greenness", cr.greenness, "G/(R+G+B)", "Normalised green chromatic coordinate");
            result("Excess green (ExG)", cr.exg, "chromatic", "2g - r - b");
            result("VARI", cr.vari, "index", "(G-R)/(G+R-B), RGB only (not NDVI)");
            result("Chlorosis", cr.chlorosisPct, "% of tissue", "Yellowish pixels among plant tissue");
            result("Lesion / necrosis", cr.lesionPct, "% of tissue", "Brown pixels among plant tissue");
            result("Canopy cover", cr.coverPct, "%", "Green pixel share of region");
            resultBox.addView(Ui.muted(this, String.format(Locale.US, "Mean leaf RGB (%.0f, %.0f, %.0f) from %d plant pixels of %d sampled.",
                    cr.meanR, cr.meanG, cr.meanB, cr.plantPixels, cr.pixels)));
        } else if (method == 1) {
            double wcm;
            try {
                wcm = Double.parseDouble(widthCm);
            } catch (NumberFormatException e) {
                wcm = Double.NaN;
            }
            if (!(wcm > 0) || wcm > 1000) {
                resultBox.addView(Ui.banner(this, "Invalid calibration: enter the real width of the selected region in cm (0-1000). Measurement rejected.", Ui.RED));
                return;
            }
            if (!regionView.hasSelection())
                resultBox.addView(Ui.banner(this, "No region selected: the whole image width is assumed to be " + Ui.fmt(wcm) + " cm.", Ui.ORANGE));
            ImageMeasure.ColorResult cr = ImageMeasure.colors(bmp, r);
            double area = ImageMeasure.leafAreaCm2(cr, r, wcm);
            result("Leaf area", area, "cm²", "Green pixel share × calibrated region area (" + Ui.fmt(wcm) + " cm wide)");
            result("Canopy cover", cr.coverPct, "%", "Green pixel share of region");
            resultBox.addView(Ui.muted(this, "Uncertainty: depends on calibration accuracy, perspective and segmentation. Keep the camera parallel to the leaf. Typical error is not yet established."));
        } else if (method == 3) {
            if (!(refPxPerCm > 0)) {
                resultBox.addView(Ui.banner(this, "Invalid calibration: set a reference of known length first. Measurement rejected.", Ui.RED));
                return;
            }
            if (!regionView.hasSelection()) {
                resultBox.addView(Ui.banner(this, "Select the object to measure (drag a box around it).", Ui.ORANGE));
                return;
            }
            double hCm = r.height() / refPxPerCm, wCm = r.width() / refPxPerCm;
            double px = 3 / refPxPerCm; // ±3 px selection error
            result("Height", hCm, "cm", String.format(Locale.US, "Selection height %d px ÷ %.2f px/cm (reference %s cm)", r.height(), refPxPerCm, refCm));
            result("Length (width)", wCm, "cm", String.format(Locale.US, "Selection width %d px ÷ %.2f px/cm", r.width(), refPxPerCm));
            double rel = Math.max(r.height(), r.width()) / (double) Math.max(refRect.width(), refRect.height());
            resultBox.addView(Ui.muted(this, String.format(Locale.US, "Uncertainty about ±%.1f cm from selection, plus perspective error. ", px + 0.05 * Math.max(hCm, wCm))
                    + "Valid only when the reference and object are the same distance from the camera and the camera is square to them."));
            if (rel > 8)
                resultBox.addView(Ui.banner(this, "The object is more than 8× the reference length; extrapolation error may be large. Use a longer reference.", Ui.ORANGE));
        } else {
            ImageMeasure.GrainResult g = ImageMeasure.grains(bmp, r);
            if (g.blobs == 0) {
                resultBox.addView(Ui.banner(this, "No grains detected. Spread grains on a contrasting, plain background and retry.", Ui.RED));
                return;
            }
            result("Grain count", g.estimate, "grains", "Otsu threshold " + g.threshold + ", " + g.blobs + " blobs, median blob " + Ui.fmt(g.medianSize) + " px");
            resultBox.addView(Ui.muted(this, "Touching grains are split by median blob size. Correct the count manually below if needed."));
            EditText fix = Ui.number(this, "Manual correction (optional)", null);
            resultBox.addView(fix);
            fix.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(android.text.Editable s) {
                    try {
                        double v = Double.parseDouble(s.toString());
                        pendingResults.clear();
                        pendingResults.add(new Object[]{"Grain count", v, "grains", "Manual correction of automatic count " + g.estimate});
                    } catch (NumberFormatException ignored) {
                    }
                }
            });
        }
        final String source = src;
        resultBox.addView(Ui.button(this, "💾 Save results", Ui.pal.primary, v -> {
            for (Object[] p : pendingResults)
                db.exec("INSERT INTO measurements(type, value, unit, method, field_id, source, notes, experimental, created) VALUES(?,?,?,?,?,?,?,1,?)",
                        p[0], p[1], p[2], ImageMeasure.METHOD_VERSION + ": " + p[3], fieldId, source + (bmpPath == null ? "" : " | " + bmpPath), "", Dates.now());
            db.audit("measure.save", pendingResults.size() + " values");
            Ui.toast(this, pendingResults.size() + " results saved.");
            pendingResults.clear();
            selectTab(TAB_RECORDS);
        }));
    }

    private void setReference(String cmText) {
        double cm;
        try {
            cm = Double.parseDouble(cmText);
        } catch (NumberFormatException e) {
            cm = Double.NaN;
        }
        refCm = cmText;
        if (bmp == null || !regionView.hasSelection()) {
            Ui.toast(this, "Drag a box along the reference object first.");
            return;
        }
        if (!(cm > 0) || cm > 500) {
            Ui.info(this, "Invalid calibration", "Enter the reference length in cm (greater than 0, up to 500).");
            return;
        }
        Rect r = regionView.region();
        int longSide = Math.max(r.width(), r.height());
        if (longSide < 30) {
            Ui.info(this, "Invalid calibration", "The reference is only " + longSide + " px long in the image. Move closer or use a longer reference (at least 30 px).");
            return;
        }
        refRect = r;
        refPxPerCm = longSide / cm;
        regionView.setReference(r);
        regionView.clearSelection();
        refresh();
    }

    private void result(String type, double v, String unit, String method) {
        pendingResults.add(new Object[]{type, v, unit, method});
        LinearLayout row = Ui.hbox(this);
        row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, type, 14, Ui.pal.text, true));
        t.addView(Ui.muted(this, method));
        row.addView(t, Ui.weight(1));
        row.addView(Ui.text(this, (Math.abs(v) < 10 ? Ui.fmt2(v) : Ui.fmt(v)) + " " + unit, 16, Ui.pal.primaryDark, true));
        resultBox.addView(row);
    }

    // ------------------------------------------------------------------ records

    private void records(LinearLayout c) {
        LinearLayout card = Ui.section(c, "📒", "Saved measurements", "Export CSV", v -> open(DataExchangeActivity.class, DataExchangeActivity.TAB_EXPORT));
        List<Row> rows = db.rows("SELECT * FROM measurements ORDER BY id DESC LIMIT 200");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No measurements saved yet."));
        for (Row r : rows) {
            LinearLayout row = Ui.listRow(this, r.b("experimental") ? "⚗️" : "📏", r.s("type") + ": " + Ui.fmt2(r.d("value")) + " " + r.s("unit"),
                    r.s("created") + " · " + r.s("field_id") + " · " + r.s("method") + "\nSource: " + r.s("source")
                            + (r.b("experimental") ? "\nExperimental (unvalidated method)" : ""), null, null);
            row.setOnLongClickListener(v -> {
                Ui.dialog(this, "Delete this measurement?").setPositiveButton("Delete", (d, w) -> {
                    db.exec("DELETE FROM measurements WHERE id=?", r.s("id"));
                    db.audit("measure.delete", r.s("id"));
                    refresh();
                }).setNegativeButton("Cancel", null).show();
                return true;
            });
            card.addView(row);
        }
        card.addView(Ui.muted(this, "Long-press a record to delete it."));
    }
}
