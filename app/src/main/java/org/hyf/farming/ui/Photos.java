package org.hyf.farming.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.widget.TextView;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * ACC-03 camera support: capture (full resolution via a private provider), pick from storage, decode and save.
 * Photos stay in app-private storage unless the user explicitly exports them.
 */
public final class Photos {
    private Photos() {}

    public interface Got { void got(Bitmap b, String path); }

    public static final String AUTHORITY = "org.hyf.farming.photos";

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "photos");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public static void capture(BaseActivity a, Got cb) {
        File out = new File(dir(a), "cap_" + System.currentTimeMillis() + ".jpg");
        Uri uri = Uri.parse("content://" + AUTHORITY + "/" + out.getName());
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.launch(i, data -> {
            Bitmap b = out.length() > 0 ? decodeFile(out, 1600) : null;
            if (b == null && data != null && data.getExtras() != null && data.getExtras().get("data") instanceof Bitmap)
                b = (Bitmap) data.getExtras().get("data");
            if (b == null) {
                Ui.toast(a, "No image was captured.");
                return;
            }
            edit(a, b, out.length() > 0 ? out.getAbsolutePath() : save(a, b), cb);
        });
    }

    public static void pick(BaseActivity a, Got cb) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        a.launch(i, data -> {
            if (data == null || data.getData() == null) return;
            Bitmap b = decodeUri(a, data.getData(), 1600);
            if (b == null) {
                Ui.toast(a, "Could not read that image.");
                return;
            }
            edit(a, b, save(a, b), cb);
        });
    }

    /**
     * ACC-03 edit step before a photo is used: rotate, crop to a dragged box, reset, then confirm or cancel.
     * The edited image replaces the app-private copy; the original in the gallery is never touched.
     */
    public static void edit(BaseActivity a, Bitmap original, String path, Got cb) {
        final Bitmap[] cur = {original};
        final boolean[] changed = {false};
        android.widget.LinearLayout box = Ui.vbox(a);
        box.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), 0);
        org.hyf.farming.ui.widget.ImageRegionView view = new org.hyf.farming.ui.widget.ImageRegionView(a);
        view.setContentDescription("Photo. Drag a box to choose the crop area.");
        view.setBitmap(original);
        box.addView(view, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 340)));
        android.widget.TextView info = Ui.muted(a, "");
        Runnable describe = () -> info.setText(cur[0].getWidth() + " × " + cur[0].getHeight() + " px · drag a box, then tap Crop. Nothing is saved until you tap Use photo.");
        describe.run();
        TextView rotate, crop, reset;
        box.addView(Ui.buttonRow(a,
                rotate = Ui.outline(a, "↻ Rotate", v -> {
                    Matrix m = new Matrix();
                    m.postRotate(90);
                    cur[0] = Bitmap.createBitmap(cur[0], 0, 0, cur[0].getWidth(), cur[0].getHeight(), m, true);
                    changed[0] = true;
                    view.setBitmap(cur[0]);
                    describe.run();
                }),
                crop = Ui.outline(a, "✂️ Crop", v -> {
                    if (!view.hasSelection()) {
                        Ui.toast(a, "Drag a box over the part to keep first.");
                        return;
                    }
                    android.graphics.Rect r = view.region();
                    if (r.width() < 32 || r.height() < 32) {
                        Ui.toast(a, "Crop area is too small.");
                        return;
                    }
                    cur[0] = Bitmap.createBitmap(cur[0], r.left, r.top, r.width(), r.height());
                    changed[0] = true;
                    view.setBitmap(cur[0]);
                    describe.run();
                }),
                reset = Ui.outline(a, "Reset", v -> {
                    cur[0] = original;
                    changed[0] = false;
                    view.setBitmap(original);
                    describe.run();
                })));
        for (TextView t : new TextView[]{rotate, crop, reset}) {
            t.setSingleLine(true);
            t.setPadding(Ui.dp(a, 6), t.getPaddingTop(), Ui.dp(a, 6), t.getPaddingBottom());
        }
        box.addView(info);
        Ui.dialog(a, "📷 Check photo").setView(box)
                .setPositiveButton("Use photo", (d, w) -> {
                    String p = path;
                    if (changed[0]) {
                        if (p != null) {
                            try (FileOutputStream out = new FileOutputStream(p)) {
                                cur[0].compress(Bitmap.CompressFormat.JPEG, 88, out);
                            } catch (Exception e) {
                                p = save(a, cur[0]);
                            }
                        } else p = save(a, cur[0]);
                    }
                    cb.got(cur[0], p);
                })
                .setNegativeButton("Cancel", (d, w) -> {
                    if (path != null) {
                        //noinspection ResultOfMethodCallIgnored
                        new File(path).delete(); // discard the private copy
                    }
                    Ui.toast(a, "Photo discarded.");
                })
                .setCancelable(false)
                .show();
    }

    public static Bitmap decodeUri(Context c, Uri uri, int maxSide) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            o.inSampleSize = sample(o, maxSide);
            o.inJustDecodeBounds = false;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                return BitmapFactory.decodeStream(in, null, o);
            }
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap decodeFile(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0) return null;
        o.inSampleSize = sample(o, maxSide);
        o.inJustDecodeBounds = false;
        Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (b == null) return null;
        try {
            int or = new ExifInterface(f.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int deg = or == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : or == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : or == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
            if (deg != 0) {
                Matrix m = new Matrix();
                m.postRotate(deg);
                b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            }
        } catch (Exception ignored) {
        }
        return b;
    }

    private static int sample(BitmapFactory.Options o, int maxSide) {
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        return s;
    }

    public static String save(Context c, Bitmap b) {
        File f = new File(dir(c), "img_" + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream out = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.JPEG, 88, out);
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    /** Private provider that only lets the camera app write the photo file it was granted. */
    public static final class Provider extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        @Override
        public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            String name = uri.getLastPathSegment();
            if (name == null || name.contains("/") || name.contains("..")) throw new FileNotFoundException();
            File f = new File(dir(getContext()), name);
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode.contains("w") ? "rwt" : "r"));
        }

        @Override public String getType(Uri uri) { return "image/jpeg"; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    }
}
