package org.hyf.farming.ui;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.hyf.farming.core.Crypto;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Explicit, user-initiated file exchange through the system document picker (USB, SD card or local storage).
 * Nothing is sent over a network (OFF-01, OFF-03).
 */
public final class Docs {
    private Docs() {}

    public interface Opened { void opened(byte[] data, String name); }
    public interface Saved { void saved(Uri uri); }

    /** Max size accepted for imported packages (PKG-02 size check). */
    public static final int MAX_IMPORT = 64 * 1024 * 1024;

    public static void save(BaseActivity a, String name, String mime, byte[] data, Saved done) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, name);
        a.launch(i, res -> {
            if (res == null || res.getData() == null) return;
            try (OutputStream out = a.getContentResolver().openOutputStream(res.getData(), "w")) {
                if (out == null) throw new java.io.IOException("Cannot open destination");
                out.write(data);
                if (done != null) done.saved(res.getData());
            } catch (Exception e) {
                Ui.info(a, "Export failed", String.valueOf(e.getMessage()));
            }
        });
    }

    public static void open(BaseActivity a, Opened cb) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        a.launch(i, res -> {
            if (res == null || res.getData() == null) return;
            Uri uri = res.getData();
            String name = displayName(a, uri);
            long size = size(a, uri);
            if (size > MAX_IMPORT) {
                Ui.info(a, "File too large", name + " is larger than " + (MAX_IMPORT >> 20) + " MB and was rejected.");
                return;
            }
            try {
                InputStream in = a.getContentResolver().openInputStream(uri);
                if (in == null) throw new java.io.IOException("Cannot open file");
                cb.opened(Crypto.readAll(in), name);
            } catch (Exception e) {
                Ui.info(a, "Could not read file", String.valueOf(e.getMessage()));
            }
        });
    }

    public interface UriOpened { void opened(Uri uri, String name); }

    /** Lets the user choose a file and hands back its URI (for large files that are streamed, such as APKs). */
    public static void openUri(BaseActivity a, UriOpened cb) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        a.launch(i, res -> {
            if (res == null || res.getData() == null) return;
            cb.opened(res.getData(), displayName(a, res.getData()));
        });
    }

    public static String displayName(BaseActivity a, Uri uri) {
        try (Cursor c = a.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        }
        return uri.getLastPathSegment();
    }

    private static long size(BaseActivity a, Uri uri) {
        try (Cursor c = a.getContentResolver().query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } catch (Exception ignored) {
        }
        return -1;
    }
}
