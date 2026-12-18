package org.hyf.farming.core;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.hyf.farming.data.Db;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * PKG-01 / PKG-02 / PKG-03: imports signed institutional packages.
 *
 * Before anything changes the app checks the signature (against the trusted, non-revoked key set), the SHA-256 of the
 * payload and of every embedded file, the schema version, sizes and file paths, and whether the package was already
 * imported or has been revoked. A restore point is taken, files are staged, and database changes are applied in one
 * transaction. Records that collide with newer or equal local revisions are not overwritten: they are flagged in the
 * conflict review list (DATA-01).
 *
 * Types: license, answer (handled by their screens), voucher, keys (rotation / revocation), knowledge and forecast and
 * notice (.hyfdata), catalog (.hyfmarket), map (.hyfmap), book (.hyfbook), ai (.hyfai), update (.hyfupdate).
 */
public final class Packages {
    private Packages() {}

    public static final int SCHEMA_VERSION = 2;
    public static final long MAX_FILES_BYTES = 60L * 1024 * 1024;
    private static final Pattern SAFE_PATH = Pattern.compile("^[A-Za-z0-9_][A-Za-z0-9._-]*(/[A-Za-z0-9_][A-Za-z0-9._-]*){0,4}$");

    /** Returns a summary message; throws with a reason on rejection. */
    public static String importSigned(Context c, byte[] data) throws Exception {
        return importSigned(c, data, null);
    }

    public static String importSigned(Context c, byte[] data, Work.Progress pr) throws Exception {
        msg(pr, "Checking signature…");
        String text = new String(data, StandardCharsets.UTF_8);
        if (isImage(data)) {
            // LIC-02: a license (or any signed package that fits) delivered as a QR image file
            msg(pr, "Reading QR code…");
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) throw new Exception("The image could not be read.");
            if ((long) o.outWidth * o.outHeight > 16_000_000L)
                throw new Exception("The image is too large (" + o.outWidth + " × " + o.outHeight + "). Use the original license QR file.");
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bmp == null) throw new Exception("The image could not be read.");
            try {
                text = Qr.decode(bmp);
            } catch (IllegalArgumentException e) {
                throw new Exception("No readable license QR code in this image: " + e.getMessage());
            }
        }
        Crypto.Verified v = Crypto.verifyEnvelope(c, text, null);
        switch (v.type) {
            case "license":
                return Licensing.importLicense(c, text);
            case "answer":
                throw new Exception("This is an expert answer. Import it from Question Service › Expert Service.");
            case "voucher":
                return voucher(c, v.payload);
            case "keys":
                return keys(c, v);
            case "knowledge":
            case "forecast":
            case "catalog":
            case "notice":
            case "map":
            case "book":
            case "ai":
            case "update":
                return apply(c, v, pr);
            default:
                throw new Exception("Unsupported package type: " + v.type);
        }
    }

    /**
     * The envelope's "type" is outside the signature, so packages with a package_id must repeat it inside the
     * signed payload; otherwise a package could be relabelled (e.g. a key rotation recorded as a map package).
     */
    private static void requireSignedType(Crypto.Verified v) throws Exception {
        if (!v.type.equals(v.payload.optString("type", null)))
            throw new Exception("The package type is not covered by the signature (payload type \""
                    + v.payload.optString("type", "missing") + "\", envelope type \"" + v.type + "\"). It was rejected.");
    }

    /** A file named inside a package payload, resolved under dir with the same path rules as embedded files. */
    private static File contained(File dir, String name) throws Exception {
        if (!SAFE_PATH.matcher(name).matches() || name.contains(".."))
            throw new Exception("Unsafe file path in package: " + name);
        File f = new File(dir, name);
        if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator))
            throw new Exception("Unsafe file path in package: " + name);
        return f;
    }

    /** BMP, PNG or JPEG file signature. */
    private static boolean isImage(byte[] d) {
        if (d.length < 4) return false;
        return (d[0] == 'B' && d[1] == 'M') || ((d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G')
                || ((d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8);
    }

    private static void msg(Work.Progress p, String m) {
        if (p != null) p.message(m);
    }

    /** LIC-03: signed credit voucher bound to this installation; duplicate serials are rejected. */
    private static String voucher(Context c, JSONObject p) throws Exception {
        String serial = p.getString("serial");
        if (!p.getString("installation").equals(Prefs.installationId(c)))
            throw new Exception("This voucher was issued for another installation.");
        double amount = p.getDouble("amount");
        if (amount <= 0) throw new Exception("Invalid voucher amount.");
        Db db = Db.get(c);
        if (db.scalar("SELECT 1 FROM revocations WHERE kind='voucher' AND value=?", serial) != null)
            throw new Exception("Voucher " + serial + " has been revoked by the institution.");
        if (db.scalar("SELECT 1 FROM ledger WHERE serial=?", serial) != null)
            throw new Exception("Voucher " + serial + " has already been used.");
        db.exec("INSERT INTO ledger(ts, amount, description, serial, status) VALUES(?,?,?,?,?)",
                Dates.now(), amount, "Voucher top-up", serial, "provisional");
        db.audit("voucher.import", serial + " " + amount);
        return "Voucher " + serial + " added: " + String.format(Locale.US, "$%.2f", amount)
                + ". The balance stays provisional until the institution reconciles it.";
    }

    // ------------------------------------------------------------------ SEC-02 key rotation and revocation

    private static String keys(Context c, Crypto.Verified v) throws Exception {
        requireSignedType(v);
        JSONObject p = v.payload;
        String id = p.getString("package_id");
        Db db = Db.get(c);
        if (db.scalar("SELECT 1 FROM packages WHERE id=?", id) != null)
            throw new Exception("Package " + id + " has already been imported.");
        if (db.scalar("SELECT 1 FROM revocations WHERE kind='package' AND value=?", id) != null)
            throw new Exception("Package " + id + " has been revoked by the institution.");
        String reason = p.optString("reason", "");
        String now = Dates.now();
        SQLiteDatabase w = db.getWritableDatabase();
        int added = 0, revoked = 0;
        w.beginTransaction();
        try {
            JSONArray add = p.optJSONArray("add");
            if (add != null) for (int i = 0; i < add.length(); i++) {
                JSONObject k = add.getJSONObject(i);
                byte[] spki = Crypto.unb64(k.getString("pub"));
                java.security.KeyFactory.getInstance("EC").generatePublic(new java.security.spec.X509EncodedKeySpec(spki)); // must parse
                ContentValues cv = new ContentValues();
                cv.put("kid", Crypto.kid(spki));
                cv.put("pub", Crypto.b64(spki));
                cv.put("purpose", k.optString("purpose", "signing"));
                cv.put("added", now);
                cv.put("package_id", id);
                w.insertWithOnConflict("trusted_keys", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                added++;
            }
            String[][] lists = {{"revoke_keys", "key"}, {"revoke_packages", "package"}, {"revoke_licenses", "license"}, {"revoke_vouchers", "voucher"}};
            for (String[] l : lists) {
                JSONArray a = p.optJSONArray(l[0]);
                if (a == null) continue;
                for (int i = 0; i < a.length(); i++) {
                    ContentValues cv = new ContentValues();
                    cv.put("kind", l[1]);
                    cv.put("value", a.getString(i));
                    cv.put("reason", reason);
                    cv.put("added", now);
                    cv.put("package_id", id);
                    w.insertWithOnConflict("revocations", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                    revoked++;
                }
            }
            record(w, id, "keys", p.optString("publisher", "Institute"), 1, added + " key(s) added, " + revoked + " revocation(s)", null);
            // never leave the device without a usable key
            boolean bundledRevoked;
            try (Cursor cur = w.rawQuery("SELECT 1 FROM revocations WHERE kind='key' AND value=?", new String[]{bundledKid(c)})) {
                bundledRevoked = cur.moveToFirst();
            }
            long others;
            try (Cursor cur = w.rawQuery("SELECT COUNT(*) FROM trusted_keys WHERE kid NOT IN (SELECT value FROM revocations WHERE kind='key')", null)) {
                cur.moveToFirst();
                others = cur.getLong(0);
            }
            if (bundledRevoked && others == 0) throw new Exception("This package would revoke every trusted key. It was rejected.");
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
        db.audit("keys.import", id + " +" + added + " keys, " + revoked + " revocations (signed by " + v.kid + ")");
        return "Key update " + id + " applied: " + added + " verification key(s) added, " + revoked + " revocation(s) recorded."
                + (reason.isEmpty() ? "" : "\nReason: " + reason);
    }

    private static String bundledKid(Context c) throws Exception {
        byte[] spki = Crypto.unb64(new String(Crypto.readAll(c.getResources().openRawResource(org.hyf.farming.R.raw.institution_pub)),
                StandardCharsets.UTF_8).trim());
        return Crypto.kid(spki);
    }

    // ------------------------------------------------------------------ embedded files

    /** A file carried inside a package payload: {"name": "tiles/15/1/2.png", "sha256": "…", "data": "<base64>"}. */
    private static final class Staged {
        String name;
        byte[] bytes;
    }

    private static List<Staged> files(JSONObject p) throws Exception {
        List<Staged> out = new ArrayList<>();
        JSONArray a = p.optJSONArray("files");
        if (a == null) return out;
        long total = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject f = a.getJSONObject(i);
            String name = f.getString("name");
            if (!SAFE_PATH.matcher(name).matches() || name.contains(".."))
                throw new Exception("Unsafe file path in package: " + name);
            byte[] b = Crypto.unb64(f.getString("data"));
            total += b.length;
            if (total > MAX_FILES_BYTES) throw new Exception("Package files exceed " + (MAX_FILES_BYTES >> 20) + " MB.");
            if (!Crypto.sha256Hex(b).equalsIgnoreCase(f.optString("sha256")))
                throw new Exception("File " + name + " failed its SHA-256 check.");
            Staged s = new Staged();
            s.name = name;
            s.bytes = b;
            out.add(s);
        }
        return out;
    }

    private static File stage(Context c, String id, List<Staged> files) throws Exception {
        File dir = new File(new File(c.getFilesDir(), "staging"), id.replaceAll("[^A-Za-z0-9_-]", "_"));
        deleteTree(dir);
        for (Staged s : files) {
            File f = new File(dir, s.name);
            if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator))
                throw new Exception("Unsafe file path in package: " + s.name);
            //noinspection ResultOfMethodCallIgnored
            f.getParentFile().mkdirs();
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(s.bytes);
            }
        }
        return dir;
    }

    public static File contentDir(Context c, String kind, String id) {
        return new File(new File(c.getFilesDir(), kind), id.replaceAll("[^A-Za-z0-9_-]", "_"));
    }

    /**
     * After a restore or rollback: deletes content folders (books, maps, models) that no database row points into any
     * more. A folder is kept while publications.file, map_layers.dir or models.file references a path inside it, which
     * also protects base maps the user imported by hand. Returns the number of folders removed.
     */
    public static int pruneContent(Context c) {
        Db db = Db.get(c);
        List<String> refs = new ArrayList<>();
        for (String q : new String[]{"SELECT file FROM publications WHERE file IS NOT NULL AND file!=''",
                "SELECT dir FROM map_layers WHERE dir IS NOT NULL AND dir!=''",
                "SELECT file FROM models WHERE file IS NOT NULL AND file!=''"})
            for (org.hyf.farming.data.Row r : db.rows(q)) refs.add(r.values().iterator().next());
        int removed = 0;
        for (String kind : new String[]{"books", "maps", "models"}) {
            File[] dirs = new File(c.getFilesDir(), kind).listFiles();
            if (dirs == null) continue;
            for (File d : dirs) {
                String prefix = d.getAbsolutePath();
                boolean used = false;
                for (String ref : refs)
                    if (ref.equals(prefix) || ref.startsWith(prefix + File.separator)) {
                        used = true;
                        break;
                    }
                if (!used) {
                    deleteTree(d);
                    removed++;
                }
            }
        }
        return removed;
    }

    public static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteTree(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    // ------------------------------------------------------------------ data packages

    private static String apply(Context c, Crypto.Verified v, Work.Progress pr) throws Exception {
        requireSignedType(v);
        String type = v.type;
        JSONObject p = v.payload;
        String id = p.getString("package_id");
        int schema = p.optInt("schema_version", 1);
        if (schema > SCHEMA_VERSION)
            throw new Exception("Package schema " + schema + " is newer than this app supports (" + SCHEMA_VERSION + "). Update the app first.");
        Db db = Db.get(c);
        if (db.scalar("SELECT 1 FROM packages WHERE id=?", id) != null)
            throw new Exception("Package " + id + " has already been imported.");
        if (db.scalar("SELECT 1 FROM revocations WHERE kind='package' AND value=?", id) != null)
            throw new Exception("Package " + id + " has been revoked by the institution.");
        String publisher = p.optString("publisher", "Institute");

        msg(pr, "Checking embedded files…");
        List<Staged> files = files(p);
        if (pr != null) pr.check();
        File staged = files.isEmpty() ? null : stage(c, id, files);
        if (pr != null) pr.check();

        msg(pr, "Creating restore point…");
        String snap = RestorePoints.snapshot(c, "pre_" + type + "_package");
        if (snap == null) {
            deleteTree(staged);
            throw new Exception("Could not create a restore point, so nothing was imported.");
        }
        if (pr != null) pr.check();

        msg(pr, "Applying changes…");
        Result res = new Result();
        // content folder is known before any file is moved, so a failure part-way through can remove it
        File finalDir = "book".equals(type) ? contentDir(c, "books", id) : "map".equals(type) ? contentDir(c, "maps", id)
                : "ai".equals(type) ? contentDir(c, "models", id) : null;
        SQLiteDatabase w = db.getWritableDatabase();
        w.beginTransaction();
        try {
            switch (type) {
                case "knowledge": knowledge(w, p, publisher, id, res); break;
                case "forecast": forecast(w, p, publisher, res); break;
                case "catalog": catalog(w, p, id, publisher, res); break;
                case "notice": notice(w, p, publisher, res); break;
                case "book": books(c, w, p, id, publisher, staged, res); break;
                case "map": map(c, w, p, id, publisher, staged, res); break;
                case "ai": ai(c, w, p, id, publisher, staged, res); break;
                case "update": update(w, p, id, res); break;
            }
            record(w, id, type, publisher, schema, res.summary(type), snap);
            w.setTransactionSuccessful();
        } catch (Exception e) {
            if (finalDir != null) deleteTree(finalDir);
            throw e;
        } finally {
            w.endTransaction();
            deleteTree(staged);
        }
        if (res.frame != null) Geo.setFrame(c, res.frame); // preferences change only after the database commit
        if ("map".equals(type)) Geo.reproject(c);
        db.audit("package.import", type + " " + id + " (" + res.summary(type) + ", signed by " + v.kid + ")");
        String out = "Package " + id + " from " + publisher + " imported: " + res.summary(type) + ".";
        if (res.conflicts > 0)
            out += "\n\n" + res.conflicts + " record(s) were not overwritten because this device has the same or a newer revision. "
                    + "Review them under Data Import / Export › Packages › Conflicts.";
        if (res.note != null) out += "\n\n" + res.note;
        return out;
    }

    private static final class Result {
        int inserted, updated, conflicts, skipped;
        String note;
        Geo.Frame frame; // map packages: new georeferenced frame, saved after commit

        String summary(String type) {
            StringBuilder b = new StringBuilder();
            b.append(inserted).append(" new");
            if (updated > 0) b.append(", ").append(updated).append(" updated");
            if (conflicts > 0) b.append(", ").append(conflicts).append(" flagged for review");
            if (skipped > 0) b.append(", ").append(skipped).append(" unchanged");
            return b.append(" ").append(type).append(" record(s)").toString();
        }
    }

    private static void record(SQLiteDatabase w, String id, String type, String publisher, int schema, String summary, String snap) {
        ContentValues pk = new ContentValues();
        pk.put("id", id);
        pk.put("type", type);
        pk.put("publisher", publisher);
        pk.put("schema_version", schema);
        pk.put("imported", Dates.now());
        pk.put("summary", summary);
        pk.put("snapshot", snap);
        w.insertOrThrow("packages", null, pk);
    }

    private static long localRev(SQLiteDatabase w, String table, String keyCol, String key) {
        try (Cursor cur = w.rawQuery("SELECT rev FROM " + table + " WHERE " + keyCol + "=? LIMIT 1", new String[]{key})) {
            return cur.moveToFirst() ? (cur.isNull(0) ? 1 : cur.getLong(0)) : -1;
        }
    }

    private static void conflict(SQLiteDatabase w, String entity, String ref, long local, long incoming, JSONObject o, String publisher, String pkg) {
        ContentValues cv = new ContentValues();
        cv.put("entity", entity);
        cv.put("ref", ref);
        cv.put("local_rev", local);
        cv.put("incoming_rev", incoming);
        cv.put("incoming", o.toString());
        cv.put("publisher", publisher);
        cv.put("package_id", pkg);
        cv.put("created", Dates.now());
        w.insertOrThrow("conflicts", null, cv);
    }

    // ---- knowledge (.hyfdata)

    private static void knowledge(SQLiteDatabase w, JSONObject p, String publisher, String pkg, Result res) throws Exception {
        JSONArray arts = p.getJSONArray("articles");
        for (int i = 0; i < arts.length(); i++) {
            JSONObject a = arts.getJSONObject(i);
            switch (upsertArticle(w, a, publisher, false)) {
                case 0: res.inserted++; break;
                case 1: res.updated++; break;
                case 3: res.skipped++; break;
                default:
                    conflict(w, "article", a.optString("id"), localRev(w, "articles", "ext_id", a.optString("id")), a.optInt("rev", 1), a, publisher, pkg);
                    res.conflicts++;
            }
        }
    }

    /** 0 inserted, 1 updated, 2 conflict, 3 identical. Articles with an "id" are matched on it; "rev" orders revisions. */
    static int upsertArticle(SQLiteDatabase w, JSONObject a, String publisher, boolean force) throws Exception {
        String ext = a.optString("id", "");
        int rev = a.optInt("rev", 1);
        String title = a.getString("title"), summary = a.optString("summary"), body = a.getString("body");
        String tags = a.optString("tags", "");
        if (!ext.isEmpty()) {
            long local = localRev(w, "articles", "ext_id", ext);
            if (local >= 0) {
                String cur;
                try (Cursor cc = w.rawQuery("SELECT body FROM articles WHERE ext_id=?", new String[]{ext})) {
                    cur = cc.moveToFirst() ? cc.getString(0) : null;
                }
                if (body.equals(cur) && rev <= local) return 3;
                if (!force && rev <= local) return 2;
                ContentValues cv = new ContentValues();
                cv.put("title", title);
                cv.put("summary", summary);
                cv.put("body", body);
                cv.put("category", a.optString("category", "Technology"));
                cv.put("kind", a.optString("kind", "General knowledge"));
                cv.put("crop", a.optString("crop", "All"));
                cv.put("tags", tags);
                cv.put("year", a.optInt("year", java.time.LocalDate.now().getYear()));
                cv.put("source", a.optString("source", publisher));
                cv.put("status", "approved");
                cv.put("rev", Math.max(rev, (int) local + (force && rev <= local ? 1 : 0)));
                w.update("articles", cv, "ext_id=?", new String[]{ext});
                long docid;
                try (Cursor cc = w.rawQuery("SELECT id FROM articles WHERE ext_id=?", new String[]{ext})) {
                    cc.moveToFirst();
                    docid = cc.getLong(0);
                }
                ContentValues f = new ContentValues();
                f.put("title", title);
                f.put("summary", summary);
                f.put("body", body);
                f.put("tags", tags);
                w.update("articles_fts", f, "docid=?", new String[]{String.valueOf(docid)});
                return 1;
            }
        }
        long rowId = Db.addArticle(w, title, summary, body, a.optString("category", "Technology"), a.optString("kind", "General knowledge"),
                a.optString("crop", "All"), tags, a.optInt("year", java.time.LocalDate.now().getYear()), a.optString("source", publisher), "approved");
        ContentValues cv = new ContentValues();
        cv.put("ext_id", ext.isEmpty() ? null : ext);
        cv.put("rev", rev);
        w.update("articles", cv, "id=?", new String[]{String.valueOf(rowId)});
        return 0;
    }

    // ---- forecast and notices

    private static void forecast(SQLiteDatabase w, JSONObject p, String publisher, Result res) throws Exception {
        String issued = p.getString("issued"), region = p.optString("region", ""), src = "Imported: " + publisher;
        JSONArray days = p.getJSONArray("days");
        if (days.length() == 0) throw new Exception("Forecast package has no days.");
        w.delete("forecasts", "day>=? AND region=?", new String[]{days.getJSONObject(0).getString("day"), region});
        for (int i = 0; i < days.length(); i++) {
            JSONObject d = days.getJSONObject(i);
            ContentValues cv = new ContentValues();
            cv.put("region", region);
            cv.put("day", d.getString("day"));
            cv.put("cond", d.optString("cond"));
            cv.put("icon", d.optString("icon", "⛅"));
            cv.put("hi", d.getDouble("hi"));
            cv.put("lo", d.getDouble("lo"));
            cv.put("rain", d.optDouble("rain", 0));
            cv.put("source", src);
            cv.put("issued", issued);
            w.insertOrThrow("forecasts", null, cv);
            res.inserted++;
        }
        JSONArray bulletins = p.optJSONArray("bulletins");
        if (bulletins != null) for (int i = 0; i < bulletins.length(); i++) {
            JSONObject b = bulletins.getJSONObject(i);
            ContentValues cv = new ContentValues();
            cv.put("region", b.optString("region", region));
            cv.put("year", b.optInt("year", java.time.LocalDate.now().getYear()));
            cv.put("title", b.getString("title"));
            cv.put("body", b.getString("body"));
            cv.put("source", publisher);
            cv.put("issued", b.optString("issued", issued));
            w.insertOrThrow("bulletins", null, cv);
            res.inserted++;
        }
    }

    private static void notice(SQLiteDatabase w, JSONObject p, String publisher, Result res) throws Exception {
        ContentValues cv = new ContentValues();
        cv.put("title", p.getString("title"));
        cv.put("body", p.getString("body"));
        cv.put("source", publisher);
        cv.put("date", p.optString("date", Dates.today()));
        w.insertOrThrow("notices", null, cv);
        res.inserted = 1;
    }

    // ---- catalog (.hyfmarket)

    private static void catalog(SQLiteDatabase w, JSONObject p, String pkg, String publisher, Result res) throws Exception {
        JSONArray items = p.getJSONArray("products");
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.getJSONObject(i);
            switch (upsertProduct(w, o, false)) {
                case 0: res.inserted++; break;
                case 1: res.updated++; break;
                default:
                    conflict(w, "product", o.optString("id"), localRev(w, "products", "ext_id", o.optString("id")), o.optInt("rev", 1), o, publisher, pkg);
                    res.conflicts++;
            }
        }
        // MAT-03: prices and stock are as of the catalog's own issue date
        res.note = "Catalog dated " + p.optString("issued", Dates.now()) + ". Prices and stock are as of that date.";
    }

    static int upsertProduct(SQLiteDatabase w, JSONObject o, boolean force) throws Exception {
        String ext = o.optString("id", "");
        int rev = o.optInt("rev", 1);
        ContentValues cv = new ContentValues();
        for (String k : new String[]{"name", "category", "unit", "company", "mfg_date", "reg_no", "reg_date", "contact", "specs", "icon", "certificate"})
            cv.put(k, o.optString(k));
        cv.put("price", o.getDouble("price"));
        cv.put("stock", o.optInt("stock"));
        cv.put("status", "approved");
        cv.put("mine", 0);
        cv.put("rev", rev);
        if (!ext.isEmpty()) {
            long local = localRev(w, "products", "ext_id", ext);
            if (local >= 0) {
                if (!force && rev <= local) return 2;
                cv.put("rev", Math.max(rev, (int) local + 1));
                w.update("products", cv, "ext_id=?", new String[]{ext});
                return 1;
            }
            cv.put("ext_id", ext);
        }
        cv.put("created", Dates.now());
        w.insertOrThrow("products", null, cv);
        return 0;
    }

    // ---- publications (.hyfbook)

    private static File books(Context c, SQLiteDatabase w, JSONObject p, String id, String publisher, File staged, Result res) throws Exception {
        JSONArray pubs = p.getJSONArray("publications");
        File dir = contentDir(c, "books", id);
        if (staged != null) moveTree(staged, dir);
        for (int i = 0; i < pubs.length(); i++) {
            JSONObject o = pubs.getJSONObject(i);
            String file = o.optString("file", "");
            if (!file.isEmpty()) {
                File f = contained(dir, file);
                if (!f.exists()) throw new Exception("Publication file " + file + " is listed but not included.");
                o.put("_path", f.getAbsolutePath());
            }
            switch (upsertPublication(w, o, publisher, false)) {
                case 0: res.inserted++; break;
                case 1: res.updated++; break;
                default:
                    conflict(w, "publication", o.optString("id"), localRev(w, "publications", "ext_id", o.optString("id")), o.optInt("rev", 1), o, publisher, id);
                    res.conflicts++;
            }
        }
        return dir;
    }

    static int upsertPublication(SQLiteDatabase w, JSONObject o, String publisher, boolean force) throws Exception {
        String ext = o.optString("id", "");
        int rev = o.optInt("rev", 1);
        ContentValues cv = new ContentValues();
        cv.put("title", o.getString("title"));
        cv.put("authors", o.optString("authors"));
        String type = o.optString("type", "Reference Book");
        cv.put("type", type);
        cv.put("year", o.optInt("year", java.time.LocalDate.now().getYear()));
        cv.put("publisher", o.optString("publisher", publisher));
        cv.put("pages", o.optInt("pages", 0));
        cv.put("licensed", o.optBoolean("licensed", false) ? 1 : 0);
        cv.put("summary", o.optString("summary"));
        cv.put("published", o.optString("published", o.optInt("year", 2024) + "-01-01"));
        cv.put("rev", rev);
        if (o.has("_path")) cv.put("file", o.getString("_path"));
        if (!ext.isEmpty()) {
            long local = localRev(w, "publications", "ext_id", ext);
            if (local >= 0) {
                if (!force && rev <= local) return 2;
                cv.put("rev", Math.max(rev, (int) local + 1));
                w.update("publications", cv, "ext_id=?", new String[]{ext});
                return 1;
            }
            cv.put("ext_id", ext);
        }
        cv.put("popularity", 0);
        w.insertOrThrow("publications", null, cv);
        return 0;
    }

    // ---- offline maps (.hyfmap)

    private static File map(Context c, SQLiteDatabase w, JSONObject p, String id, String publisher, File staged, Result res) throws Exception {
        File dir = contentDir(c, "maps", id);
        if (staged != null) moveTree(staged, dir);
        String name = p.optString("name", "Offline map " + id);
        JSONObject base = p.optJSONObject("base");
        Geo.Frame frame = Geo.frame(c);
        if (base != null) {
            String kind = base.optString("kind", "image");
            ContentValues cv = new ContentValues();
            cv.put("id", id);
            cv.put("name", name);
            cv.put("kind", kind);
            cv.put("dir", dir.getAbsolutePath());
            cv.put("package_id", id);
            cv.put("imported", Dates.now());
            if ("image".equals(kind)) {
                String file = base.getString("file");
                if (!contained(dir, file).exists()) throw new Exception("Base map image " + file + " is missing from the package.");
                Geo.Frame b = new Geo.Frame(base.getDouble("north"), base.getDouble("south"), base.getDouble("east"), base.getDouble("west"));
                if (!b.valid()) throw new Exception("Base map bounds are invalid.");
                cv.put("north", b.north);
                cv.put("south", b.south);
                cv.put("east", b.east);
                cv.put("west", b.west);
                cv.put("zoom", 0);
                frame = b;
            } else if ("tiles".equals(kind)) {
                // slippy tiles stored as tiles/z/x/y.png; the frame covers the chosen zoom level
                int zoom = base.getInt("zoom");
                double n = -90, s = 90, e = -180, wv = 180;
                File zdir = new File(dir, "tiles/" + zoom);
                File[] xs = zdir.listFiles();
                if (xs == null || xs.length == 0) throw new Exception("No tiles for zoom " + zoom + " in the package.");
                int count = 0;
                for (File xd : xs) {
                    File[] ys = xd.listFiles();
                    if (ys == null) continue;
                    int x = Integer.parseInt(xd.getName());
                    for (File yf : ys) {
                        int y = Integer.parseInt(yf.getName().replaceAll("\\..*$", ""));
                        n = Math.max(n, Geo.tileLat(y, zoom));
                        s = Math.min(s, Geo.tileLat(y + 1, zoom));
                        wv = Math.min(wv, Geo.tileLon(x, zoom));
                        e = Math.max(e, Geo.tileLon(x + 1, zoom));
                        count++;
                    }
                }
                if (count > 256) throw new Exception("Too many tiles at zoom " + zoom + " (" + count + "); the limit is 256.");
                cv.put("north", n);
                cv.put("south", s);
                cv.put("east", e);
                cv.put("west", wv);
                cv.put("zoom", zoom);
                frame = new Geo.Frame(n, s, e, wv);
            } else throw new Exception("Unknown base map kind: " + kind);
            w.insertWithOnConflict("map_layers", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            res.frame = frame;
            res.inserted++;
        }
        JSONObject gj = p.optJSONObject("geojson");
        if (gj != null) {
            List<Geo.Feature> fs = Geo.readGeoJson(gj);
            if (frame == null) {
                List<double[]> all = new ArrayList<>();
                for (Geo.Feature f : fs) all.addAll(f.ring);
                frame = Geo.around(all, 0.15);
                res.frame = frame;
            }
            for (Geo.Feature f : fs) {
                switch (upsertField(w, f, frame, "package " + id, false)) {
                    case 0: res.inserted++; break;
                    case 1: res.updated++; break;
                    case 3: res.skipped++; break;
                    default:
                        JSONObject o = new JSONObject();
                        o.put("id", f.id);
                        o.put("name", f.name);
                        o.put("crop", f.crop);
                        o.put("variety", f.variety);
                        o.put("rev", f.rev);
                        o.put("geo", Geo.ringToGeo(f.ring));
                        conflict(w, "field", f.id, localRev(w, "fields", "id", f.id), f.rev, o, publisher, id);
                        res.conflicts++;
                }
            }
        }
        return dir;
    }

    /** 0 inserted, 1 updated, 2 conflict, 3 identical. Field IDs are stable; "rev" orders boundary revisions. */
    public static int upsertField(SQLiteDatabase w, Geo.Feature f, Geo.Frame frame, String source, boolean force) {
        String geo = Geo.ringToGeo(f.ring);
        double ha = Math.round(Geo.areaM2(f.ring) / 100) / 100.0;
        long local = localRev(w, "fields", "id", f.id);
        ContentValues cv = new ContentValues();
        cv.put("geo", geo);
        cv.put("polygon", frame == null ? null : Geo.toPolygon(frame, f.ring));
        cv.put("area", ha);
        cv.put("source", source);
        cv.put("updated", Dates.now());
        if (local >= 0) {
            String cur;
            try (Cursor cc = w.rawQuery("SELECT geo FROM fields WHERE id=?", new String[]{f.id})) {
                cur = cc.moveToFirst() ? cc.getString(0) : null;
            }
            if (geo.equals(cur)) return 3;
            if (!force && f.rev <= local) return 2;
            cv.put("rev", Math.max(f.rev, (int) local + 1));
            if (!f.crop.isEmpty() && !"Unassigned".equals(f.crop)) cv.put("crop", f.crop);
            w.update("fields", cv, "id=?", new String[]{f.id});
            return 1;
        }
        cv.put("id", f.id);
        cv.put("name", f.name);
        cv.put("crop", f.crop);
        cv.put("variety", f.variety);
        cv.put("stage", "-");
        cv.put("status", "ok");
        cv.put("rev", f.rev);
        w.insertOrThrow("fields", null, cv);
        return 0;
    }

    // ---- AI packages (.hyfai)

    private static File ai(Context c, SQLiteDatabase w, JSONObject p, String id, String publisher, File staged, Result res) throws Exception {
        File dir = contentDir(c, "models", id);
        if (staged != null) moveTree(staged, dir);
        JSONObject m = p.optJSONObject("model");
        if (m != null) {
            ContentValues cv = new ContentValues();
            String file = m.optString("file", "");
            File f = file.isEmpty() ? null : contained(dir, file);
            if (f != null && !f.exists()) throw new Exception("Model file " + file + " is missing from the package.");
            cv.put("id", m.getString("id"));
            cv.put("name", m.optString("name", m.getString("id")));
            cv.put("version", m.optString("version", "1"));
            cv.put("kind", m.optString("kind", "generative"));
            cv.put("runtime", m.optString("runtime", ""));
            cv.put("min_ram_mb", m.optInt("min_ram_mb", 4096));
            cv.put("size", f == null ? 0 : f.length());
            cv.put("sha256", f == null ? "" : Crypto.sha256Hex(Crypto.readAll(new java.io.FileInputStream(f))));
            cv.put("file", f == null ? "" : f.getAbsolutePath());
            cv.put("package_id", id);
            cv.put("imported", Dates.now());
            w.insertWithOnConflict("models", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            res.inserted++;
        }
        // approved question-and-answer pairs extend the retrieval assistant (AI-02) and the Data Browser (KB-01)
        JSONArray qa = p.optJSONArray("qa");
        if (qa != null) for (int i = 0; i < qa.length(); i++) {
            JSONObject q = qa.getJSONObject(i);
            JSONObject a = new JSONObject();
            a.put("id", q.optString("id", ""));
            a.put("rev", q.optInt("rev", 1));
            a.put("title", q.getString("q"));
            a.put("summary", q.getString("a").length() > 160 ? q.getString("a").substring(0, 157) + "…" : q.getString("a"));
            a.put("body", "Question: " + q.getString("q") + "\n\nAnswer: " + q.getString("a"));
            a.put("category", q.optString("category", "Plant Protection"));
            a.put("kind", "Expert Q&A");
            a.put("crop", q.optString("crop", "All"));
            a.put("tags", q.optString("tags", "expert answer"));
            a.put("year", q.optInt("year", java.time.LocalDate.now().getYear()));
            a.put("source", q.optString("source", publisher));
            switch (upsertArticle(w, a, publisher, false)) {
                case 0: res.inserted++; break;
                case 1: res.updated++; break;
                case 3: res.skipped++; break;
                default:
                    conflict(w, "article", a.optString("id"), localRev(w, "articles", "ext_id", a.optString("id")), a.optInt("rev", 1), a, publisher, id);
                    res.conflicts++;
            }
        }
        if (m != null && !"rules".equals(m.optString("kind")))
            res.note = "The model is stored and verified. This build runs the built-in retrieval assistant; a generative runtime ("
                    + m.optString("runtime", "unspecified") + ") is not included, so the model is listed but not executed.";
        return dir;
    }

    // ---- update manifest (.hyfupdate)

    private static void update(SQLiteDatabase w, JSONObject p, String id, Result res) throws Exception {
        String sha = p.getString("apk_sha256");
        if (!sha.matches("[0-9a-fA-F]{64}")) throw new Exception("The update manifest has an invalid APK hash.");
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("version_code", p.getInt("version_code"));
        cv.put("version_name", p.optString("version_name"));
        cv.put("apk_sha256", sha.toLowerCase(Locale.US));
        cv.put("size", p.optLong("size", 0));
        cv.put("notes", p.optString("notes"));
        cv.put("package_id", id);
        cv.put("imported", Dates.now());
        w.insertOrThrow("updates", null, cv);
        res.inserted = 1;
        res.note = "Copy the matching APK to this device and verify it under Data Import / Export › Packages › App update.";
    }

    // ------------------------------------------------------------------ conflict review (DATA-01)

    /** Applies (useIncoming) or dismisses a flagged conflict. */
    public static void resolve(Context c, long conflictId, boolean useIncoming) throws Exception {
        Db db = Db.get(c);
        org.hyf.farming.data.Row r = db.row("SELECT * FROM conflicts WHERE id=?", conflictId);
        if (r == null || !r.s("resolved").isEmpty()) return;
        SQLiteDatabase w = db.getWritableDatabase();
        w.beginTransaction();
        try {
            if (useIncoming) {
                JSONObject o = new JSONObject(r.s("incoming"));
                switch (r.s("entity")) {
                    case "article": upsertArticle(w, o, r.s("publisher"), true); break;
                    case "product": upsertProduct(w, o, true); break;
                    case "publication": upsertPublication(w, o, r.s("publisher"), true); break;
                    case "field": {
                        Geo.Feature f = new Geo.Feature();
                        f.id = o.getString("id");
                        f.name = o.optString("name", f.id);
                        f.crop = o.optString("crop", "");
                        f.variety = o.optString("variety", "");
                        f.rev = o.optInt("rev", 1);
                        f.ring = Geo.parseGeo(o.getString("geo"));
                        upsertField(w, f, Geo.frame(c), "package " + r.s("package_id"), true);
                        break;
                    }
                }
            }
            ContentValues cv = new ContentValues();
            cv.put("resolution", useIncoming ? "incoming applied" : "local kept");
            cv.put("resolved", Dates.now());
            w.update("conflicts", cv, "id=?", new String[]{String.valueOf(conflictId)});
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
        if ("field".equals(r.s("entity"))) Geo.reproject(c);
        db.audit("conflict.resolve", r.s("entity") + " " + r.s("ref") + ": " + (useIncoming ? "incoming" : "local"));
    }

    private static void moveTree(File from, File to) throws Exception {
        deleteTree(to);
        //noinspection ResultOfMethodCallIgnored
        to.getParentFile().mkdirs();
        if (!from.renameTo(to)) throw new Exception("Could not move staged files into place.");
    }
}
