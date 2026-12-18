package org.hyf.farming.core;

import android.content.Context;

import org.hyf.farming.data.Db;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;

/** PKG-02 / DATA-02: local database snapshots taken before imports so any change can be rolled back. */
public final class RestorePoints {
    private RestorePoints() {}

    public static final int KEEP = 8;

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "restore_points");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    /** Copies the database to a new restore point; returns its path or null on failure. */
    public static synchronized String snapshot(Context c, String label) {
        try {
            // flush pending writes: the database uses a rollback journal, so the main file is consistent between transactions
            File src = c.getDatabasePath(Db.NAME);
            String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS", Locale.US));
            File dst = new File(dir(c), label.replaceAll("[^A-Za-z0-9_-]", "_") + "_" + ts + ".db");
            // hold the database connection while copying, so no other thread (e.g. a sensor link) commits mid-copy
            android.database.sqlite.SQLiteDatabase w = Db.get(c).getWritableDatabase();
            w.beginTransaction();
            try {
                copy(src, dst);
            } finally {
                w.endTransaction();
            }
            prune(c);
            return dst.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    public static File[] list(Context c) {
        File[] all = dir(c).listFiles();
        if (all == null) return new File[0];
        Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return all;
    }

    private static void prune(Context c) {
        File[] all = list(c);
        for (int i = KEEP; i < all.length; i++) //noinspection ResultOfMethodCallIgnored
            all[i].delete();
    }

    public static void copy(File src, File dst) throws IOException {
        try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(dst)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            out.getFD().sync();
        }
    }
}
