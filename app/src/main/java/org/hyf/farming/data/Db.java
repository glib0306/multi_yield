package org.hyf.farming.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.hyf.farming.core.Dates;

import java.util.ArrayList;
import java.util.List;

/**
 * Local SQLite store. All data stays on the device; there is no server (OFF-03).
 * DATA-01: schema changes are added as numbered migrations in {@link #onUpgrade}; user data is never dropped.
 */
public final class Db extends SQLiteOpenHelper {
    public static final String NAME = "hyf.db";
    public static final int VERSION = 2;

    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    /** Used by backup restore before the database file is replaced. */
    public static synchronized void closeInstance() {
        if (instance != null) instance.close();
        instance = null;
    }

    private Db(Context c) {
        super(c, NAME, null, VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        // A single rollback-journal file keeps backups to one consistent file.
        db.disableWriteAheadLogging();
        db.setForeignKeyConstraintsEnabled(false);
    }

    private static final String[] SCHEMA = {
            "CREATE TABLE fields(id TEXT PRIMARY KEY, name TEXT, area REAL, crop TEXT, variety TEXT, stage TEXT," +
                    " status TEXT, planting_date TEXT, harvest_date TEXT, polygon TEXT, rev INTEGER DEFAULT 1, updated TEXT)",
            "CREATE TABLE activities(id INTEGER PRIMARY KEY AUTOINCREMENT, field_id TEXT, date TEXT, type TEXT," +
                    " description TEXT, done INTEGER DEFAULT 0, created TEXT)",
            "CREATE TABLE yields(year INTEGER PRIMARY KEY, tonnes REAL)",
            "CREATE TABLE articles(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, summary TEXT, body TEXT," +
                    " category TEXT, kind TEXT, crop TEXT, tags TEXT, year INTEGER, source TEXT, status TEXT, views INTEGER DEFAULT 0)",
            "CREATE VIRTUAL TABLE articles_fts USING fts4(title, summary, body, tags)",
            "CREATE TABLE chemicals(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, class TEXT, mode TEXT, targets TEXT," +
                    " crops TEXT, restrictions TEXT, jurisdiction TEXT, revision TEXT, source TEXT)",
            "CREATE TABLE bookmarks(kind TEXT, ref_id TEXT, title TEXT, created TEXT, PRIMARY KEY(kind, ref_id))",
            "CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, ref_id TEXT, title TEXT, ts TEXT)",
            "CREATE TABLE publications(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, authors TEXT, type TEXT, year INTEGER," +
                    " publisher TEXT, pages INTEGER, popularity INTEGER, licensed INTEGER, summary TEXT, published TEXT)",
            "CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, category TEXT, price REAL, unit TEXT," +
                    " stock INTEGER, company TEXT, mfg_date TEXT, reg_no TEXT, reg_date TEXT, contact TEXT, specs TEXT," +
                    " icon TEXT, certificate TEXT, status TEXT, mine INTEGER DEFAULT 0, image TEXT, created TEXT)",
            "CREATE TABLE requests(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, product_id INTEGER, product_name TEXT," +
                    " qty REAL, unit TEXT, note TEXT, status TEXT, created TEXT)",
            "CREATE TABLE measurements(id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT, value REAL, unit TEXT, method TEXT," +
                    " field_id TEXT, source TEXT, notes TEXT, experimental INTEGER DEFAULT 0, created TEXT)",
            "CREATE TABLE sensors(id TEXT PRIMARY KEY, name TEXT, location TEXT, kind TEXT, battery INTEGER, x REAL, y REAL," +
                    " calibration TEXT, last_seen TEXT)",
            "CREATE TABLE readings(id INTEGER PRIMARY KEY AUTOINCREMENT, sensor_id TEXT, ts TEXT, temperature REAL, humidity REAL," +
                    " soil_moisture REAL, ph REAL, ec REAL, light REAL, co2 REAL, wind REAL, source TEXT)",
            "CREATE INDEX readings_sensor_ts ON readings(sensor_id, ts)",
            "CREATE TABLE forecasts(id INTEGER PRIMARY KEY AUTOINCREMENT, region TEXT, day TEXT, cond TEXT, icon TEXT," +
                    " hi REAL, lo REAL, rain REAL, source TEXT, issued TEXT)",
            "CREATE TABLE bulletins(id INTEGER PRIMARY KEY AUTOINCREMENT, region TEXT, year INTEGER, title TEXT, body TEXT," +
                    " source TEXT, issued TEXT, opened INTEGER DEFAULT 0)",
            "CREATE TABLE conversations(id INTEGER PRIMARY KEY AUTOINCREMENT, mode TEXT, title TEXT, status TEXT," +
                    " priority INTEGER, created TEXT, package_id TEXT)",
            "CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, conv_id INTEGER, role TEXT, text TEXT, image TEXT," +
                    " citations TEXT, saved INTEGER DEFAULT 0, created TEXT)",
            "CREATE TABLE notices(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, body TEXT, source TEXT, date TEXT, read INTEGER DEFAULT 0)",
            "CREATE TABLE feedback(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT, created TEXT, response TEXT, responded TEXT)",
            "CREATE TABLE ledger(id INTEGER PRIMARY KEY AUTOINCREMENT, ts TEXT, amount REAL, description TEXT, serial TEXT UNIQUE, status TEXT)",
            "CREATE TABLE licenses(serial TEXT PRIMARY KEY, installation TEXT, entitlements TEXT, valid_from TEXT," +
                    " valid_until TEXT, issued TEXT, imported TEXT)",
            "CREATE TABLE audit(id INTEGER PRIMARY KEY AUTOINCREMENT, ts TEXT, event TEXT, detail TEXT)",
            "CREATE TABLE quotes(id INTEGER PRIMARY KEY AUTOINCREMENT, region TEXT, text TEXT, author TEXT, source TEXT, year TEXT)",
            "CREATE TABLE packages(id TEXT PRIMARY KEY, type TEXT, publisher TEXT, schema_version INTEGER, imported TEXT, summary TEXT)",
    };

    /** Version 2: key rotation/revocation, conflict review, models, offline maps, update manifests, revision metadata. */
    private static final String[] V2 = {
            "CREATE TABLE trusted_keys(kid TEXT PRIMARY KEY, pub TEXT, purpose TEXT, added TEXT, package_id TEXT)",
            "CREATE TABLE revocations(kind TEXT, value TEXT, reason TEXT, added TEXT, package_id TEXT, PRIMARY KEY(kind, value))",
            "CREATE TABLE conflicts(id INTEGER PRIMARY KEY AUTOINCREMENT, entity TEXT, ref TEXT, local_rev INTEGER, incoming_rev INTEGER," +
                    " incoming TEXT, publisher TEXT, package_id TEXT, created TEXT, resolution TEXT, resolved TEXT)",
            "CREATE TABLE models(id TEXT PRIMARY KEY, name TEXT, version TEXT, kind TEXT, runtime TEXT, min_ram_mb INTEGER," +
                    " size INTEGER, sha256 TEXT, file TEXT, package_id TEXT, imported TEXT)",
            "CREATE TABLE map_layers(id TEXT PRIMARY KEY, name TEXT, kind TEXT, dir TEXT, north REAL, south REAL, east REAL, west REAL," +
                    " zoom INTEGER, package_id TEXT, imported TEXT, visible INTEGER DEFAULT 1)",
            "CREATE TABLE updates(id TEXT PRIMARY KEY, version_code INTEGER, version_name TEXT, apk_sha256 TEXT, size INTEGER," +
                    " notes TEXT, package_id TEXT, imported TEXT)",
            "ALTER TABLE packages ADD COLUMN snapshot TEXT",
            "ALTER TABLE articles ADD COLUMN ext_id TEXT",
            "ALTER TABLE articles ADD COLUMN rev INTEGER DEFAULT 1",
            "ALTER TABLE products ADD COLUMN ext_id TEXT",
            "ALTER TABLE products ADD COLUMN rev INTEGER DEFAULT 1",
            "ALTER TABLE publications ADD COLUMN ext_id TEXT",
            "ALTER TABLE publications ADD COLUMN rev INTEGER DEFAULT 1",
            "ALTER TABLE publications ADD COLUMN file TEXT",
            "ALTER TABLE fields ADD COLUMN geo TEXT",
            "ALTER TABLE fields ADD COLUMN source TEXT",
            "ALTER TABLE readings ADD COLUMN rain REAL",
            "ALTER TABLE sensors ADD COLUMN link TEXT",
            "CREATE INDEX articles_ext ON articles(ext_id)",
            "CREATE INDEX products_ext ON products(ext_id)",
            "CREATE INDEX publications_ext ON publications(ext_id)",
    };

    @Override
    public void onCreate(SQLiteDatabase db) {
        for (String s : SCHEMA) db.execSQL(s);
        for (String s : V2) db.execSQL(s);
        Seed.run(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Numbered migrations only add tables and columns; user data is never dropped (DATA-01).
        if (oldVersion < 2) for (String s : V2) db.execSQL(s);
    }

    // ------------------------------------------------------------------ helpers

    private static String[] strArgs(Object[] args) {
        String[] a = new String[args.length];
        for (int i = 0; i < args.length; i++) a[i] = args[i] == null ? null : String.valueOf(args[i]);
        return a;
    }

    public List<Row> rows(String sql, Object... args) {
        List<Row> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, strArgs(args))) {
            String[] cols = c.getColumnNames();
            while (c.moveToNext()) {
                Row r = new Row();
                for (int i = 0; i < cols.length; i++) r.put(cols[i], c.getString(i));
                out.add(r);
            }
        }
        return out;
    }

    public Row row(String sql, Object... args) {
        List<Row> r = rows(sql, args);
        return r.isEmpty() ? null : r.get(0);
    }

    public String scalar(String sql, Object... args) {
        try (Cursor c = getReadableDatabase().rawQuery(sql, strArgs(args))) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public double num(String sql, Object... args) {
        String s = scalar(sql, args);
        try {
            return s == null ? 0 : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public void exec(String sql, Object... args) {
        getWritableDatabase().execSQL(sql, args);
    }

    public long insert(String table, ContentValues cv) {
        return getWritableDatabase().insertOrThrow(table, null, cv);
    }

    public void audit(String event, String detail) {
        ContentValues cv = new ContentValues();
        cv.put("ts", Dates.now());
        cv.put("event", event);
        cv.put("detail", detail);
        getWritableDatabase().insert("audit", null, cv);
    }

    public void history(String kind, String refId, String title) {
        exec("DELETE FROM history WHERE kind=? AND ref_id=?", kind, refId);
        exec("INSERT INTO history(kind, ref_id, title, ts) VALUES(?,?,?,?)", kind, refId, title, Dates.now());
        exec("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY id DESC LIMIT 50)");
    }

    public boolean isBookmarked(String kind, String refId) {
        return scalar("SELECT 1 FROM bookmarks WHERE kind=? AND ref_id=?", kind, refId) != null;
    }

    public boolean toggleBookmark(String kind, String refId, String title) {
        if (isBookmarked(kind, refId)) {
            exec("DELETE FROM bookmarks WHERE kind=? AND ref_id=?", kind, refId);
            return false;
        }
        exec("INSERT INTO bookmarks(kind, ref_id, title, created) VALUES(?,?,?,?)", kind, refId, title, Dates.now());
        return true;
    }

    /** Inserts an article and its full-text index entry. */
    public static long addArticle(SQLiteDatabase db, String title, String summary, String body, String category,
                                  String kind, String crop, String tags, int year, String source, String status) {
        ContentValues cv = new ContentValues();
        cv.put("title", title);
        cv.put("summary", summary);
        cv.put("body", body);
        cv.put("category", category);
        cv.put("kind", kind);
        cv.put("crop", crop);
        cv.put("tags", tags);
        cv.put("year", year);
        cv.put("source", source);
        cv.put("status", status);
        long id = db.insertOrThrow("articles", null, cv);
        ContentValues f = new ContentValues();
        f.put("docid", id);
        f.put("title", title);
        f.put("summary", summary);
        f.put("body", body);
        f.put("tags", tags);
        db.insertOrThrow("articles_fts", null, f);
        return id;
    }

    /** Current ledger balance (provisional until reconciled by the institution, LIC-03). */
    public double balance() {
        return num("SELECT COALESCE(SUM(amount),0) FROM ledger");
    }
}
