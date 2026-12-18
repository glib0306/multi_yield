package org.hyf.farming.screens;

import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.hyf.farming.core.Crypto;
import org.hyf.farming.core.Geo;
import org.hyf.farming.core.SecureStore;
import org.hyf.farming.core.SerialLink;
import org.hyf.farming.core.Csv;
import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Packages;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.core.RestorePoints;
import org.hyf.farming.core.Work;
import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Docs;
import org.hyf.farming.ui.Photos;
import org.hyf.farming.ui.Ui;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Data Import / Export / Backup / Packages. All exchange is explicit and file-based (OFF-03); imports are
 * validated and atomic, with a restore point for rollback (PKG-02, DATA-02, NFR-04).
 */
public class DataExchangeActivity extends BaseActivity {
    public static final int TAB_IMPORT = 0, TAB_EXPORT = 1, TAB_BACKUP = 2, TAB_PACKAGES = 3;

    // ------------------------------------------------------------------ import definitions

    static final class Kind {
        final String name, table;
        final String[] cols, required, numeric, dates;
        final String[][] aliases;

        Kind(String name, String table, String[] cols, String[] required, String[] numeric, String[] dates, String[][] aliases) {
            this.name = name;
            this.table = table;
            this.cols = cols;
            this.required = required;
            this.numeric = numeric;
            this.dates = dates;
            this.aliases = aliases;
        }
    }

    static final Kind[] KINDS = {
            new Kind("Crop & Field Data", "fields",
                    new String[]{"id", "name", "area", "crop", "variety", "stage", "planting_date", "harvest_date"},
                    new String[]{"id", "area", "crop"}, new String[]{"area"}, new String[]{"planting_date", "harvest_date"},
                    new String[][]{{"id", "fieldid", "fieldcode", "field"}, {"name", "fieldname"}, {"area", "areaha", "hectares"}, {"crop", "cropname"},
                            {"variety"}, {"stage", "growthstage"}, {"planting_date", "plantingdate", "planted"}, {"harvest_date", "harvestdate"}}),
            new Kind("Sensor readings", "readings",
                    new String[]{"sensor_id", "ts", "temperature", "humidity", "soil_moisture", "ph", "ec", "light", "co2", "wind", "rain"},
                    new String[]{"sensor_id", "ts"}, new String[]{"temperature", "humidity", "soil_moisture", "ph", "ec", "light", "co2", "wind", "rain"}, new String[]{},
                    new String[][]{{"sensor_id", "sensorid", "sensor", "node", "deviceid"}, {"ts", "timestamp", "time", "datetime"},
                            {"temperature", "temp", "temperaturec"}, {"humidity", "rh", "humiditypct"}, {"soil_moisture", "soilmoisture", "moisture"},
                            {"ph", "soilph"}, {"ec", "soilec"}, {"light", "lux", "lightlux"}, {"co2", "co2ppm"}, {"wind", "windspeed"}, {"rain", "rainfall", "rainmm", "precipitation"}}),
            new Kind("Measurements", "measurements",
                    new String[]{"type", "value", "unit", "method", "field_id", "created", "notes"},
                    new String[]{"type", "value"}, new String[]{"value"}, new String[]{},
                    new String[][]{{"type", "measurement"}, {"value"}, {"unit", "units"}, {"method"}, {"field_id", "fieldid", "field"},
                            {"created", "date", "timestamp"}, {"notes", "note"}}),
            new Kind("Activities / Diary", "activities",
                    new String[]{"field_id", "date", "type", "description", "done"},
                    new String[]{"field_id", "date", "type"}, new String[]{"done"}, new String[]{"date"},
                    new String[][]{{"field_id", "fieldid", "field"}, {"date"}, {"type", "activity"}, {"description", "details", "note"}, {"done", "completed"}}),
    };

    private int kind = 0;
    private byte[] csvData;
    private String csvName;
    private boolean optUpdate = true, optSkipDup = true, optValidate = true, optBackup = true;
    private String status;

    // export state
    private final boolean[] exportSel = {true, true, true, false, false};
    private int readingsRange = 0; // 0: 7 days, 1: 30 days, 2: all
    private boolean exportHeader = true;

    @Override protected String screenTitle() { return "Data Exchange"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_farm; }
    @Override protected String screenSubtitle() { return "Import, export and back up data by USB, SD card or local storage"; }
    @Override protected String screenIcon() { return "🔄"; }
    @Override protected String[] tabs() { return new String[]{"📥 Data Import", "📤 Data Export", "🛡️ Backup & Restore", "📦 Packages"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        c.addView(Ui.banner(this, "📴 All transfers are file-based. Nothing is sent over a network.", Ui.BLUE));
        switch (tab) {
            case TAB_EXPORT: export(c); break;
            case TAB_BACKUP: backup(c); break;
            case TAB_PACKAGES: packages(c); break;
            default: importer(c);
        }
    }

    // ------------------------------------------------------------------ import

    private static String norm(String s) { return s.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", ""); }

    private int[] mapping(List<String> header, Kind k) {
        int[] map = new int[k.cols.length];
        Arrays.fill(map, -1);
        for (int i = 0; i < k.cols.length; i++)
            for (int h = 0; h < header.size(); h++)
                for (String a : k.aliases[i])
                    if (norm(header.get(h)).equals(norm(a))) {
                        map[i] = h;
                        break;
                    }
        return map;
    }

    private void importer(LinearLayout c) {
        LinearLayout src = Ui.section(c, "📂", "1. Choose file and data type", null, null);
        src.addView(Ui.body(this, csvName == null ? "No file selected." : "📄 " + csvName + " (" + Ui.fmt(csvData.length / 1024.0) + " KB)"));
        src.addView(Ui.button(this, "📁 Browse… (CSV from Excel, logger SD card or USB)", Ui.pal.primary, v -> Docs.open(this, (data, name) -> {
            csvData = data;
            csvName = name;
            status = null;
            refresh();
        })));
        List<View> kinds = list();
        for (int i = 0; i < KINDS.length; i++) {
            final int k = i;
            kinds.add(Ui.toggle(this, KINDS[i].name, kind == i, v -> { kind = k; status = null; refresh(); }));
        }
        src.addView(Ui.muted(this, "Data type / target:"));
        src.addView(Ui.strip(this, kinds));
        src.addView(Ui.muted(this, "Excel workbooks: save as CSV (UTF-8) first. Images, GIS and database sources use signed packages (see Packages)."));

        Kind k = KINDS[kind];
        if (csvData != null) {
            List<List<String>> rows = Csv.parse(new String(csvData, StandardCharsets.UTF_8));
            if (rows.size() < 1) {
                c.addView(Ui.banner(this, "The file is empty.", Ui.RED));
                return;
            }
            List<String> header = rows.get(0);
            int[] map = mapping(header, k);
            LinearLayout m = Ui.section(c, "🔗", "2. Data mapping (file columns → system fields)", null, null);
            List<String[]> mr = new ArrayList<>();
            String sample = rows.size() > 1 ? "" : null;
            for (int i = 0; i < k.cols.length; i++) {
                boolean req = Arrays.asList(k.required).contains(k.cols[i]);
                String fileCol = map[i] >= 0 ? header.get(map[i]) : (req ? "❌ missing" : "—");
                String s = map[i] >= 0 && rows.size() > 1 && map[i] < rows.get(1).size() ? rows.get(1).get(map[i]) : "";
                mr.add(new String[]{(map[i] >= 0 ? "☑ " : "☐ ") + fileCol, k.cols[i] + (req ? " *" : ""), s});
            }
            m.addView(Ui.table(this, new String[]{"File column", "System field", "Sample"}, mr, new float[]{1.3f, 1.2f, 1f}, null));

            LinearLayout pv = Ui.section(c, "👁️", "File preview (first 5 rows of " + (rows.size() - 1) + ")", null, null);
            List<String[]> prev = new ArrayList<>();
            for (int i = 1; i < Math.min(6, rows.size()); i++) prev.add(rows.get(i).toArray(new String[0]));
            int show = Math.min(header.size(), 6);
            pv.addView(Ui.table(this, header.subList(0, show).toArray(new String[0]), prev, null, null));

            LinearLayout opt = Ui.section(c, "⚙️", "3. Import options", null, null);
            opt.addView(check("Update existing records (by ID)", optUpdate, () -> optUpdate = !optUpdate));
            opt.addView(check("Skip duplicate records", optSkipDup, () -> optSkipDup = !optSkipDup));
            opt.addView(check("Validate data before import", optValidate, () -> optValidate = !optValidate));
            opt.addView(check("Create restore point before import", optBackup, () -> optBackup = !optBackup));
            opt.addView(Ui.buttonRow(this,
                    Ui.outline(this, "♻ Clear", v -> { csvData = null; csvName = null; status = null; refresh(); }),
                    Ui.button(this, "⬆ Import Data", Ui.pal.primary, v -> runImport(rows, map, k))));
        }
        if (status != null) {
            LinearLayout st = Ui.section(c, "✅", "Import status", null, null);
            st.addView(Ui.body(this, status));
        }
    }

    private View check(String label, boolean on, Runnable toggle) {
        return Ui.listRow(this, on ? "☑️" : "⬜", label, null, null, v -> {
            toggle.run();
            refresh();
        });
    }

    private void runImport(List<List<String>> rows, int[] map, Kind k) {
        for (String r : k.required) {
            int idx = Arrays.asList(k.cols).indexOf(r);
            if (map[idx] < 0) {
                Ui.info(this, "Missing column", "Required field \"" + r + "\" is not mapped. Rename the column in the file.");
                return;
            }
        }
        Work.run(this, "Importing " + k.name, true, pr -> doImport(rows, map, k, pr), msg -> {
            status = msg;
            refresh();
        }, e -> {
            status = "❌ " + (e instanceof Work.Cancelled ? e.getMessage() : "Import failed and was rolled back: " + e.getMessage());
            refresh();
        });
    }

    private String doImport(List<List<String>> rows, int[] map, Kind k, Work.Progress pr) throws Exception {
        if (optBackup) {
            pr.message("Creating restore point…");
            if (RestorePoints.snapshot(this, "pre_import") == null) throw new Exception("Could not create the restore point.");
        }
        int imported = 0, updated = 0, skipped = 0, errors = 0;
        List<String> errs = new ArrayList<>();
        SQLiteDatabase w = db.getWritableDatabase();
        w.beginTransaction();
        try {
            for (int r = 1; r < rows.size(); r++) {
                if (r % 200 == 0) {
                    pr.check();
                    pr.percent(100 * r / rows.size());
                    pr.message("Row " + r + " of " + (rows.size() - 1));
                }
                List<String> line = rows.get(r);
                ContentValues cv = new ContentValues();
                String bad = null;
                for (int i = 0; i < k.cols.length; i++) {
                    String col = k.cols[i];
                    String val = map[i] >= 0 && map[i] < line.size() ? line.get(map[i]).trim() : "";
                    if (val.isEmpty()) {
                        if (Arrays.asList(k.required).contains(col)) bad = "missing " + col;
                        continue;
                    }
                    if (optValidate && Arrays.asList(k.numeric).contains(col)) {
                        try {
                            cv.put(col, Double.parseDouble(val));
                            continue;
                        } catch (NumberFormatException e) {
                            bad = col + " is not a number (\"" + val + "\")";
                        }
                    }
                    if (optValidate && Arrays.asList(k.dates).contains(col) && Dates.parse(val) == null) bad = col + " is not a yyyy-mm-dd date";
                    if (optValidate && col.equals("ts")) {
                        try {
                            LocalDateTime.parse(val.length() > 16 ? val.substring(0, 16) : val, Dates.TS);
                            val = val.length() > 16 ? val.substring(0, 16) : val;
                        } catch (Exception e) {
                            bad = "ts must be yyyy-MM-dd HH:mm";
                        }
                    }
                    cv.put(col, val);
                }
                if (bad != null) {
                    errors++;
                    if (errs.size() < 5) errs.add("Row " + (r + 1) + ": " + bad);
                    continue;
                }
                int res = upsert(w, k, cv);
                if (res == 1) imported++;
                else if (res == 2) updated++;
                else skipped++;
            }
            if (k.table.equals("readings")) {
                w.execSQL("INSERT OR IGNORE INTO sensors(id, name, location, kind, battery, x, y, calibration, last_seen) "
                        + "SELECT DISTINCT sensor_id, 'Node ' || sensor_id, 'Unassigned', 'Imported', 100, 0.5, 0.5, 'Unknown', '' FROM readings");
                w.execSQL("UPDATE sensors SET last_seen=(SELECT MAX(ts) FROM readings r WHERE r.sensor_id=sensors.id) WHERE id IN (SELECT DISTINCT sensor_id FROM readings)");
            }
            pr.check();
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
        db.audit("import.csv", k.table + " +" + imported + " ~" + updated + " skip " + skipped + " err " + errors);
        StringBuilder sb = new StringBuilder("Import completed.\nRecords imported: " + imported + "   Updated: " + updated + "   Skipped: " + skipped
                + "   Errors: " + errors);
        for (String e : errs) sb.append("\n• ").append(e);
        if (optBackup) sb.append("\n\nA restore point was created (Backup & Restore tab) in case you need to undo this import.");
        return sb.toString();
    }

    /** Returns 1 inserted, 2 updated, 0 skipped. */
    private int upsert(SQLiteDatabase w, Kind k, ContentValues cv) {
        switch (k.table) {
            case "fields": {
                String id = cv.getAsString("id");
                boolean exists = db.scalar("SELECT 1 FROM fields WHERE id=?", id) != null;
                cv.put("updated", Dates.now());
                if (exists) {
                    if (!optUpdate) return 0;
                    cv.remove("id");
                    w.update("fields", cv, "id=?", new String[]{id});
                    w.execSQL("UPDATE fields SET rev=rev+1 WHERE id=?", new Object[]{id});
                    return 2;
                }
                if (!cv.containsKey("name")) cv.put("name", id);
                cv.put("status", "ok");
                cv.put("polygon", "");
                w.insertOrThrow("fields", null, cv);
                return 1;
            }
            case "readings": {
                if (optSkipDup && db.scalar("SELECT 1 FROM readings WHERE sensor_id=? AND ts=?", cv.getAsString("sensor_id"), cv.getAsString("ts")) != null)
                    return 0;
                cv.put("source", "Imported CSV " + (csvName == null ? "" : csvName));
                w.insertOrThrow("readings", null, cv);
                return 1;
            }
            case "measurements": {
                if (!cv.containsKey("created")) cv.put("created", Dates.now());
                if (optSkipDup && db.scalar("SELECT 1 FROM measurements WHERE type=? AND value=? AND created=?",
                        cv.getAsString("type"), cv.getAsString("value"), cv.getAsString("created")) != null) return 0;
                cv.put("source", "Imported CSV " + (csvName == null ? "" : csvName));
                w.insertOrThrow("measurements", null, cv);
                return 1;
            }
            default: {
                String desc = cv.getAsString("description");
                if (optSkipDup && db.scalar("SELECT 1 FROM activities WHERE field_id=? AND date=? AND type=? AND COALESCE(description,'')=?",
                        cv.getAsString("field_id"), cv.getAsString("date"), cv.getAsString("type"), desc == null ? "" : desc) != null) return 0;
                if (!cv.containsKey("done")) cv.put("done", 1);
                cv.put("created", Dates.now());
                w.insertOrThrow("activities", null, cv);
                return 1;
            }
        }
    }

    // ------------------------------------------------------------------ export

    private static final String[] EXPORT_NAMES = {"Field records", "Activities / diary", "Measurements", "Sensor readings", "Requests & orders"};

    private void export(LinearLayout c) {
        LinearLayout sel = Ui.section(c, "📋", "Select data to export", null, null);
        List<View> cells = list();
        String[] icons = {"🌾", "📅", "📏", "📡", "🛒"};
        for (int i = 0; i < EXPORT_NAMES.length; i++) {
            final int k = i;
            cells.add(Ui.toggle(this, icons[i] + " " + EXPORT_NAMES[i] + (exportSel[i] ? " ✓" : ""), exportSel[i], v -> {
                exportSel[k] = !exportSel[k];
                refresh();
            }));
        }
        sel.addView(Ui.grid(this, cells, Ui.cols(this, 3, 2)));

        LinearLayout opt = Ui.section(c, "⚙️", "Export options", null, null);
        List<View> rr = list();
        String[] rn = {"Sensor data: last 7 days", "Last 30 days", "All"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            rr.add(Ui.toggle(this, rn[i], readingsRange == i, v -> { readingsRange = k; refresh(); }));
        }
        opt.addView(Ui.strip(this, rr));
        opt.addView(check("Include header (column names)", exportHeader, () -> exportHeader = !exportHeader));
        opt.addView(Ui.kv(this, "Data format", "CSV (UTF-8), opens in Excel"));
        opt.addView(Ui.kv(this, "File names", "HYF_<dataset>_" + Dates.today() + ".csv"));

        LinearLayout pv = Ui.section(c, "👁️", "Data preview (Field records, first 5 rows)", null, null);
        List<String[]> rows = new ArrayList<>();
        for (Row r : db.rows("SELECT id, crop, variety, planting_date, area FROM fields ORDER BY id LIMIT 5"))
            rows.add(new String[]{r.s("id"), r.s("crop"), r.s("variety"), r.s("planting_date"), Ui.fmt(r.d("area"))});
        pv.addView(Ui.table(this, new String[]{"Field_ID", "Crop", "Variety", "Planting_Date", "Area_ha"}, rows, null, null));

        c.addView(Ui.buttonRow(this, Ui.button(this, "⬆ Export Data to folder…", Ui.pal.primary, v -> exportNow())));
    }

    private void exportNow() {
        boolean any = false;
        for (boolean b : exportSel) any |= b;
        if (!any) {
            Ui.toast(this, "Select at least one dataset.");
            return;
        }
        Ui.dialog(this, "Export data?").setMessage("CSV files will be written to the folder you choose (USB, SD card or local storage). "
                + "They may contain farm records and locations. Nothing is sent over a network.")
                .setPositiveButton("Choose folder", (d, w) -> launch(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), res -> {
                    if (res == null || res.getData() == null) return;
                    writeExports(res.getData());
                })).setNegativeButton("Cancel", null).show();
    }

    private void writeExports(Uri tree) {
        String since = readingsRange == 0 ? Dates.plusDays(-7) : readingsRange == 1 ? Dates.plusDays(-30) : "0000";
        Object[][] sets = {
                {"fields", "SELECT id, name, area, crop, variety, stage, status, planting_date, harvest_date, rev, updated FROM fields ORDER BY id", new String[]{"id", "name", "area", "crop", "variety", "stage", "status", "planting_date", "harvest_date", "rev", "updated"}, null},
                {"activities", "SELECT field_id, date, type, description, done FROM activities ORDER BY date", new String[]{"field_id", "date", "type", "description", "done"}, null},
                {"measurements", "SELECT type, value, unit, method, field_id, created, source, experimental, notes FROM measurements ORDER BY id", new String[]{"type", "value", "unit", "method", "field_id", "created", "source", "experimental", "notes"}, null},
                {"sensor_readings", "SELECT sensor_id, ts, temperature, humidity, soil_moisture, ph, ec, light, co2, wind, source FROM readings WHERE ts>=? ORDER BY sensor_id, ts", new String[]{"sensor_id", "ts", "temperature", "humidity", "soil_moisture", "ph", "ec", "light", "co2", "wind", "source"}, since},
                {"requests", "SELECT kind, product_name, qty, unit, note, status, created FROM requests ORDER BY id", new String[]{"kind", "product_name", "qty", "unit", "note", "status", "created"}, null},
        };
        try {
            Uri dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            int files = 0, records = 0;
            for (int i = 0; i < sets.length; i++) {
                if (!exportSel[i]) continue;
                List<Row> rows = sets[i][3] == null ? db.rows((String) sets[i][1]) : db.rows((String) sets[i][1], sets[i][3]);
                String csv = Csv.write(rows, (String[]) sets[i][2], exportHeader);
                Uri f = DocumentsContract.createDocument(getContentResolver(), dir, "text/csv", "HYF_" + sets[i][0] + "_" + Dates.today() + ".csv");
                if (f == null) throw new java.io.IOException("Could not create file in that folder");
                try (OutputStream out = getContentResolver().openOutputStream(f)) {
                    if (out == null) throw new java.io.IOException("Cannot write file");
                    out.write(("﻿" + csv).getBytes(StandardCharsets.UTF_8));
                }
                files++;
                records += rows.size();
            }
            db.audit("export.csv", files + " files, " + records + " records");
            Ui.info(this, "Export completed", files + " file(s), " + records + " records written.");
        } catch (Exception e) {
            Ui.info(this, "Export failed", String.valueOf(e.getMessage()));
        }
    }

    // ------------------------------------------------------------------ backup & restore (DATA-02)

    private String snapshot(String label) { return RestorePoints.snapshot(this, label); }

    private static void copy(File src, File dst) throws java.io.IOException { RestorePoints.copy(src, dst); }

    private void backup(LinearLayout c) {
        LinearLayout b = Ui.section(c, "🔒", "Encrypted backup (.hyfbackup)", null, null);
        b.addView(Ui.body(this, "Includes the database, settings and photos. It is encrypted with AES-256-GCM using your backup password. "
                + "Integrity is checked on restore. The password cannot be recovered."));
        EditText p1 = Ui.password(this, "Backup password (min. 8 characters)");
        EditText p2 = Ui.password(this, "Repeat password");
        b.addView(p1);
        b.addView(p2);
        b.addView(Ui.button(this, "💾 Create backup…", Ui.pal.primary, v -> {
            String a = p1.getText().toString();
            if (a.length() < 8 || !a.equals(p2.getText().toString())) {
                Ui.toast(this, "Passwords must match and have at least 8 characters.");
                return;
            }
            Work.run(this, "Creating backup", true, pr -> {
                pr.message("Collecting database, settings and photos…");
                byte[] zip = buildBackup();
                pr.check();
                pr.message("Encrypting (AES-256-GCM)…");
                return Crypto.encrypt(zip, a);
            }, enc -> Docs.save(this, "HYF_backup_" + Dates.today() + ".hyfbackup", "application/octet-stream", enc, uri -> {
                db.audit("backup.create", (enc.length / 1024) + " KB");
                Ui.info(this, "Backup created", "Encrypted backup written (" + (enc.length / 1024) + " KB). Keep it and the password safe.");
            }), e -> Ui.info(this, "Backup failed", String.valueOf(e.getMessage())));
        }));

        LinearLayout r = Ui.section(c, "♻️", "Restore from backup", null, null);
        r.addView(Ui.body(this, "Replaces your data with the backup contents. This device's installation ID, licences, trusted keys, "
                + "revocations and credit balance are kept as they are now."));
        r.addView(Ui.button(this, "📂 Choose backup file…", Ui.ORANGE, v -> Docs.open(this, (data, name) -> {
            LinearLayout f = Ui.form(this);
            EditText pw = Ui.password(this, "Backup password");
            f.addView(Ui.muted(this, name));
            f.addView(pw);
            Ui.dialog(this, "Restore backup?").setView(f).setPositiveButton("Restore", (d, w) -> restoreBackup(data, pw.getText().toString()))
                    .setNegativeButton("Cancel", null).show();
        })));

        LinearLayout rp = Ui.section(c, "🕒", "Local restore points (rollback)", "Create now", v -> {
            Ui.toast(this, snapshot("manual") != null ? "Restore point created" : "Failed");
            refresh();
        });
        File[] pts = RestorePoints.list(this);
        if (pts.length == 0) rp.addView(Ui.muted(this, "No restore points. They are created automatically before imports."));
        else {
            for (File f : pts)
                rp.addView(Ui.listRow(this, "💾", f.getName(), Ui.fmt(f.length() / 1024.0) + " KB", "Restore", v ->
                        Ui.dialog(this, "Roll back to " + f.getName() + "?").setMessage("All changes made after this point will be lost. Licences, trusted keys, revocations and your credit balance are kept as they are now.")
                                .setPositiveButton("Roll back", (d, w) -> {
                                    try {
                                        replaceDatabase(Crypto.readAll(new FileInputStream(f)));
                                    } catch (Exception e) {
                                        Ui.info(this, "Rollback failed", String.valueOf(e.getMessage()));
                                    }
                                }).setNegativeButton("Cancel", null).show()));
        }
    }

    private byte[] buildBackup() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos)) {
            zip.putNextEntry(new ZipEntry("hyf.db"));
            zip.write(Crypto.readAll(new FileInputStream(getDatabasePath(Db.NAME))));
            zip.closeEntry();
            JSONObject prefs = new JSONObject();
            for (Map.Entry<String, ?> e : Prefs.sp(this).getAll().entrySet()) {
                JSONObject o = new JSONObject();
                Object v = e.getValue();
                o.put("t", v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : v instanceof Boolean ? "b" : "s");
                o.put("v", String.valueOf(v));
                prefs.put(e.getKey(), o);
            }
            zip.putNextEntry(new ZipEntry("prefs.json"));
            zip.write(prefs.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            File[] photos = Photos.dir(this).listFiles();
            if (photos != null) for (File p : photos) {
                zip.putNextEntry(new ZipEntry("photos/" + p.getName()));
                zip.write(Crypto.readAll(new FileInputStream(p)));
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("manifest.json"));
            JSONObject man = new JSONObject();
            man.put("format", "hyf-backup-1");
            man.put("created", Dates.now());
            man.put("db_version", Db.VERSION);
            zip.write(man.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bos.toByteArray();
    }

    private void restoreBackup(byte[] data, String password) {
        Work.run(this, "Restoring backup", false, pr -> {
            pr.message("Decrypting and checking integrity…");
            return Crypto.decrypt(data, password);
        }, this::restorePlain, e -> Ui.info(this, "Restore failed",
                "The password is wrong or the file is damaged (" + e.getMessage() + ")."+"\n\nYour current data was not changed."));
    }

    /**
     * Security state that never comes from a backup or a restore point: licences, trusted keys, the credit ledger and
     * the audit log are kept from the current database, revocations are merged. A backup is protected only by the
     * user's own password, so its database must not be able to add keys or licences, undo revocations or spending.
     */
    private static final String[] KEEP_TABLES = {"licenses", "trusted_keys", "ledger", "audit"};
    private static final String MERGE_TABLE = "revocations";
    /** Settings that belong to this device and its clock seal, never restored. */
    private static final java.util.Set<String> DEVICE_PREFS = new java.util.HashSet<>(Arrays.asList(
            "installation_id", "last_seen_ms", "trusted_ms", "clock_mac", "clock_rollback", "clock_tamper"));

    private void restorePlain(byte[] plain) {
        try {
            byte[] dbBytes = null, prefs = null;
            List<Object[]> photos = new ArrayList<>();
            try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(plain))) {
                ZipEntry e;
                while ((e = zin.getNextEntry()) != null) {
                    String n = e.getName();
                    if (n.contains("..")) throw new Exception("Unsafe path in backup: " + n); // PKG-02 path validation
                    ByteArrayOutputStream o = new ByteArrayOutputStream();
                    byte[] b = new byte[65536];
                    int r;
                    while ((r = zin.read(b)) > 0) o.write(b, 0, r);
                    if (n.equals("hyf.db")) dbBytes = o.toByteArray();
                    else if (n.equals("prefs.json")) prefs = o.toByteArray();
                    else if (n.startsWith("photos/") && n.indexOf('/', 7) < 0 && n.length() > 7) photos.add(new Object[]{n.substring(7), o.toByteArray()});
                }
            }
            if (dbBytes == null) throw new Exception("Backup does not contain a database.");
            JSONObject prefsJson = prefs == null ? null : new JSONObject(new String(prefs, StandardCharsets.UTF_8));
            // 1. check everything before changing anything
            File checked = validateDatabase(dbBytes);
            // 2. swap the database (keeps security tables, takes a restore point first)
            swapDatabase(checked);
            // 3. only now photos and settings
            for (Object[] p : photos) try (FileOutputStream out = new FileOutputStream(new File(Photos.dir(this), (String) p[0]))) {
                out.write((byte[]) p[1]);
            }
            if (prefsJson != null) {
                SharedPreferences.Editor ed = Prefs.sp(this).edit();
                for (Iterator<String> it = prefsJson.keys(); it.hasNext(); ) {
                    String k = it.next();
                    if (DEVICE_PREFS.contains(k)) continue;
                    JSONObject v = prefsJson.getJSONObject(k);
                    String t = v.getString("t"), sv = v.getString("v");
                    switch (t) {
                        case "i": ed.putInt(k, Integer.parseInt(sv)); break;
                        case "l": ed.putLong(k, Long.parseLong(sv)); break;
                        case "f": ed.putFloat(k, Float.parseFloat(sv)); break;
                        case "b": ed.putBoolean(k, Boolean.parseBoolean(sv)); break;
                        default: ed.putString(k, sv);
                    }
                }
                ed.commit();
            }
            Geo.reproject(this);
            restarted("Restore complete.");
        } catch (Exception e) {
            Ui.info(this, "Restore failed", String.valueOf(e.getMessage()) + "\n\nYour current data was not changed.");
        }
    }

    /** Rollback to a restore point (same protections as a backup restore). */
    private void replaceDatabase(byte[] dbBytes) throws Exception {
        swapDatabase(validateDatabase(dbBytes));
        Geo.reproject(this);
        restarted("Rollback complete.");
    }

    /** Writes the image to a temporary file and checks it is a healthy HYF database this app can open. */
    private File validateDatabase(byte[] dbBytes) throws Exception {
        File tmp = new File(getCacheDir(), "restore_check.db");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(dbBytes);
        }
        try (SQLiteDatabase check = SQLiteDatabase.openDatabase(tmp.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            String ok;
            try (android.database.Cursor cur = check.rawQuery("PRAGMA integrity_check", null)) {
                ok = cur.moveToFirst() ? cur.getString(0) : "";
            }
            if (!"ok".equalsIgnoreCase(ok)) throw new Exception("Database integrity check failed: " + ok);
            if (check.getVersion() > Db.VERSION) throw new Exception("Backup is from a newer app version.");
            if (check.getVersion() < 1) throw new Exception("Not an HYF database (no schema version).");
            try (android.database.Cursor cur = check.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='fields'", null)) {
                if (!cur.moveToFirst()) throw new Exception("Not an HYF database.");
            }
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw e;
        }
        return tmp;
    }

    private static List<ContentValues> dumpTable(SQLiteDatabase d, String table) {
        List<ContentValues> out = new ArrayList<>();
        try (android.database.Cursor cur = d.rawQuery("SELECT * FROM " + table, null)) {
            while (cur.moveToNext()) {
                ContentValues cv = new ContentValues();
                android.database.DatabaseUtils.cursorRowToContentValues(cur, cv);
                out.add(cv);
            }
        }
        return out;
    }

    /** Replaces the database file with a validated image, carrying over the security tables. */
    private void swapDatabase(File checked) throws Exception {
        if (snapshot("pre_restore") == null) {
            //noinspection ResultOfMethodCallIgnored
            checked.delete();
            throw new Exception("Could not save a restore point of the current data, so nothing was replaced.");
        }
        SerialLink.closeAll(); // no sensor thread may write while the file is swapped
        SQLiteDatabase cur = db.getWritableDatabase();
        Map<String, List<ContentValues>> keep = new java.util.HashMap<>();
        for (String t : KEEP_TABLES) keep.put(t, dumpTable(cur, t));
        keep.put(MERGE_TABLE, dumpTable(cur, MERGE_TABLE));

        Db.closeInstance();
        File target = getDatabasePath(Db.NAME);
        File staged = new File(target.getParentFile(), "hyf_restore.tmp");
        copy(checked, staged);
        //noinspection ResultOfMethodCallIgnored
        new File(target.getPath() + "-journal").delete();
        if (!staged.renameTo(target)) {
            copy(staged, target);
            //noinspection ResultOfMethodCallIgnored
            staged.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        checked.delete();

        db = Db.get(this); // opens the restored file and runs any schema migrations
        SQLiteDatabase w = db.getWritableDatabase();
        w.beginTransaction();
        try {
            for (String t : KEEP_TABLES) {
                w.delete(t, null, null);
                for (ContentValues cv : keep.get(t)) w.insertOrThrow(t, null, cv);
            }
            for (ContentValues cv : keep.get(MERGE_TABLE)) w.insertWithOnConflict(MERGE_TABLE, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
        SecureStore.sealClock(this); // the clock seal belongs to this device, not to the backup
        int pruned = Packages.pruneContent(this); // files of packages that are no longer in the database
        db.audit("restore", "database replaced; licences, keys, ledger and revocations kept; "
                + pruned + " unused content folder(s) removed");
    }

    private void restarted(String msg) {
        Ui.toast(this, msg + " Restarting…");
        Intent i = new Intent(this, HomeActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    // ------------------------------------------------------------------ packages (PKG-01..03)

    private void packages(LinearLayout c) {
        LinearLayout imp = Ui.section(c, "📦", "Import signed package", null, null);
        imp.addView(Ui.body(this, "Institute packages are signed. Before anything changes, the app checks the signature against its trusted keys, "
                + "the SHA-256 of the content and of every embedded file, the schema version, size, file paths, duplicates and revocations. "
                + "A restore point is taken and content is applied all-or-nothing."));
        imp.addView(Ui.button(this, "📂 Choose package file…", Ui.pal.primary, v -> Docs.open(this, (data, name) ->
                Work.run(this, "Importing " + name, true, pr -> Packages.importSigned(this, data, pr), msg -> {
                    Ui.info(this, "Package imported", msg);
                    refresh();
                }, e -> {
                    db.audit("package.reject", name + ": " + e.getMessage());
                    Ui.info(this, "Package rejected", name + "\n\n" + e.getMessage() + "\n\nNothing was changed.");
                }))));

        // DATA-01: records not overwritten because the device has the same or a newer revision
        List<Row> conf = db.rows("SELECT * FROM conflicts WHERE resolved IS NULL ORDER BY id DESC");
        if (!conf.isEmpty()) {
            LinearLayout cf = Ui.section(c, "⚠️", "Conflicts to review (" + conf.size() + ")", null, null);
            cf.addView(Ui.muted(this, "These incoming records were not applied because this device already has the same or a newer revision."));
            for (Row r : conf) {
                String title = r.s("ref");
                try {
                    JSONObject o = new JSONObject(r.s("incoming"));
                    title = o.optString("title", o.optString("name", title));
                } catch (Exception ignored) {
                }
                LinearLayout item = Ui.vbox(this);
                item.addView(Ui.listRow(this, "⚠️", r.s("entity") + " · " + title,
                        "Local rev " + r.s("local_rev") + " · incoming rev " + r.s("incoming_rev") + " · from " + r.s("publisher") + " · " + r.s("created"), null, null));
                item.addView(Ui.buttonRow(this,
                        Ui.outline(this, "Keep local", v -> resolveConflict(r.l("id"), false)),
                        Ui.button(this, "Use incoming", Ui.ORANGE, v -> resolveConflict(r.l("id"), true))));
                cf.addView(item);
            }
        }

        LinearLayout hist = Ui.section(c, "🕒", "Imported packages", null, null);
        List<Row> pk = db.rows("SELECT * FROM packages ORDER BY imported DESC");
        if (pk.isEmpty()) hist.addView(Ui.muted(this, "None yet."));
        for (Row r : pk) {
            File snap = r.s("snapshot").isEmpty() ? null : new File(r.s("snapshot"));
            boolean canRollback = snap != null && snap.exists();
            hist.addView(Ui.listRow(this, "📦", r.s("type") + " · " + r.s("id"),
                    r.s("publisher") + " · " + r.s("imported") + " · " + r.s("summary"), canRollback ? "Roll back" : null,
                    canRollback ? v -> Ui.dialog(this, "Roll back package " + r.s("id") + "?")
                            .setMessage("The database returns to the state just before this package was imported (" + r.s("imported")
                                    + "). Everything changed after that, including your own records, is undone. A restore point of the current state is kept. Licences, trusted keys, revocations and your credit balance are kept as they are now.")
                            .setPositiveButton("Roll back", (d, w) -> {
                                try {
                                    db.audit("package.rollback", r.s("id"));
                                    replaceDatabase(Crypto.readAll(new FileInputStream(snap)));
                                } catch (Exception e) {
                                    Ui.info(this, "Rollback failed", String.valueOf(e.getMessage()));
                                }
                            }).setNegativeButton("Cancel", null).show() : null));
        }

        appUpdate(c);

        List<Row> models = db.rows("SELECT * FROM models ORDER BY imported DESC");
        if (!models.isEmpty()) {
            LinearLayout mc = Ui.section(c, "🧠", "AI model packages", null, null);
            for (Row m : models)
                mc.addView(Ui.listRow(this, "🧠", m.s("name") + " " + m.s("version"), m.s("kind") + " · runtime " + (m.s("runtime").isEmpty() ? "-" : m.s("runtime"))
                        + " · needs " + m.s("min_ram_mb") + " MB RAM · " + Ui.fmt(m.d("size") / 1048576.0) + " MB · SHA-256 " + shortHash(m.s("sha256")), null, null));
            mc.addView(Ui.muted(this, "Models are verified and stored. This build answers with the built-in retrieval assistant; generative runtimes are not bundled."));
        }

        LinearLayout keys = Ui.section(c, "🔑", "Trusted keys and revocations (SEC-02)", null, null);
        try {
            for (Crypto.TrustedKey k : Crypto.trustedKeys(this))
                keys.addView(Ui.listRow(this, "🔑", "Key " + k.kid, "Trusted · " + k.origin, null, null));
        } catch (Exception e) {
            keys.addView(Ui.banner(this, String.valueOf(e.getMessage()), Ui.RED));
        }
        List<Row> rev = db.rows("SELECT * FROM revocations ORDER BY added DESC LIMIT 20");
        for (Row r : rev)
            keys.addView(Ui.listRow(this, "❌", "Revoked " + r.s("kind") + " " + r.s("value"), r.s("added") + (r.s("reason").isEmpty() ? "" : " · " + r.s("reason")), null, null));
        keys.addView(Ui.muted(this, "The institution rotates keys and revokes packages, licences and vouchers with signed key packages. "
                + "This device only holds verification keys; signing keys never leave the institution."));

        LinearLayout types = Ui.section(c, "ℹ️", "Package types", null, null);
        String[][] t = {
                {".hyfdata", "Knowledge, forecasts, bulletins, notices", "Supported"},
                {".hyflicense", "Installation licence", "Supported (My Account)"},
                {".hyfquery / .hyfanswer", "Expert consultation", "Supported (Question Service)"},
                {".hyfmarket", "Materials catalog", "Supported"},
                {".hyfbackup", "Encrypted backup", "Supported (Backup tab)"},
                {".hyfmap", "Offline base map / tiles and field boundaries", "Supported"},
                {".hyfbook", "Publications with full text (PDF or text)", "Supported"},
                {".hyfai", "AI model and approved Q&A", "Q&A used; models stored"},
                {".hyfupdate", "Update manifest (APK hash)", "Supported"},
                {".hyfkeys", "Key rotation and revocation", "Supported"},
        };
        types.addView(Ui.table(this, new String[]{"Extension", "Content", "Status"}, new ArrayList<>(Arrays.asList(t)), new float[]{1.2f, 1.6f, 1.3f}, null));
    }

    private static String shortHash(String h) { return h == null || h.length() < 12 ? "-" : h.substring(0, 12) + "…"; }

    private void resolveConflict(long id, boolean incoming) {
        try {
            Packages.resolve(this, id, incoming);
            Ui.toast(this, incoming ? "Incoming record applied" : "Local record kept");
        } catch (Exception e) {
            Ui.info(this, "Could not resolve", String.valueOf(e.getMessage()));
        }
        refresh();
    }

    // ------------------------------------------------------------------ PKG-03 app update (.hyfupdate + platform signature)

    private long currentVersionCode() {
        try {
            //noinspection deprecation
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private void appUpdate(LinearLayout c) {
        Row u = db.row("SELECT * FROM updates ORDER BY version_code DESC LIMIT 1");
        LinearLayout card = Ui.section(c, "⬆️", "App update", null, null);
        long cur = currentVersionCode();
        card.addView(Ui.kv(this, "Installed version", versionName() + " (code " + cur + ")"));
        if (u == null) {
            card.addView(Ui.muted(this, "No update manifest imported. Updates arrive as a signed .hyfupdate manifest plus the APK file, both copied by USB or SD card."));
            return;
        }
        card.addView(Ui.kv(this, "Announced version", u.s("version_name") + " (code " + u.s("version_code") + ")"));
        card.addView(Ui.kv(this, "APK SHA-256", shortHash(u.s("apk_sha256"))));
        if (!u.s("notes").isEmpty()) card.addView(Ui.muted(this, u.s("notes")));
        if (u.l("version_code") <= cur) {
            card.addView(Ui.banner(this, "This version is already installed or newer.", Ui.pal.primary));
            return;
        }
        card.addView(Ui.button(this, "📂 Verify APK file and install…", Ui.pal.primary, v -> Docs.openUri(this, (uri, name) ->
                Work.run(this, "Verifying " + name, true, pr -> {
                    pr.message("Computing SHA-256…");
                    java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
                    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new Exception("Cannot open the file.");
                        byte[] b = new byte[1 << 16];
                        int n;
                        long total = 0;
                        while ((n = in.read(b)) > 0) {
                            md.update(b, 0, n);
                            total += n;
                            if ((total & 0xFFFFF) < n) pr.check();
                        }
                    }
                    StringBuilder hex = new StringBuilder();
                    for (byte x : md.digest()) hex.append(String.format(Locale.US, "%02x", x));
                    return hex.toString();
                }, hash -> {
                    if (!hash.equalsIgnoreCase(u.s("apk_sha256"))) {
                        db.audit("update.reject", name + " " + hash);
                        Ui.info(this, "APK rejected", "The file's SHA-256 does not match the signed update manifest.\n\nFile: " + hash
                                + "\nManifest: " + u.s("apk_sha256") + "\n\nDo not install it.");
                        return;
                    }
                    db.audit("update.verified", name + " " + u.s("version_name"));
                    installApk(uri);
                }, e -> Ui.info(this, "Verification failed", String.valueOf(e.getMessage()))))));
        card.addView(Ui.muted(this, "After the hash check, Android verifies the APK signature itself: an update signed with a different key is refused by the system."));
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void installApk(Uri uri) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            Ui.dialog(this, "Allow installing the update").setMessage("Android needs your permission for this app to install updates. "
                    + "Turn on \"Allow from this source\", come back, and verify the APK again.")
                    .setPositiveButton("Open settings", (d, w) -> startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception e) {
            Ui.info(this, "Cannot start installer", String.valueOf(e.getMessage()));
        }
    }
}
