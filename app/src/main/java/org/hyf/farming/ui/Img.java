package org.hyf.farming.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.R;

import java.util.Locale;

/**
 * Photo helpers. All pictures ship inside the APK (res/drawable-nodpi), so nothing is ever downloaded (OFF-01).
 * Photos are drawn as backgrounds through {@link Cover}, which centre-crops, rounds and darkens them for legible text.
 */
public final class Img {
    private Img() {}

    private static final LruCache<Integer, Bitmap> CACHE = new LruCache<Integer, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
    };

    public static Bitmap bitmap(Context c, int res) {
        if (res == 0) return null;
        Bitmap b = CACHE.get(res);
        if (b == null) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            b = BitmapFactory.decodeResource(c.getResources(), res, o);
            if (b != null) CACHE.put(res, b);
        }
        return b;
    }

    /** Centre-cropped photo drawable with rounded corners and an optional vertical or horizontal scrim. */
    public static final class Cover extends Drawable {
        private final Bitmap bmp;
        private final float radius;
        private final int[] scrim;
        private final boolean horizontal;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final Rect src = new Rect();
        private final RectF dst = new RectF();

        public Cover(Bitmap bmp, float radius, boolean horizontal, int... scrim) {
            this.bmp = bmp;
            this.radius = radius;
            this.horizontal = horizontal;
            this.scrim = scrim;
        }

        @Override
        protected void onBoundsChange(Rect b) {
            dst.set(b);
            clip.reset();
            clip.addRoundRect(dst, radius, radius, Path.Direction.CW);
            if (bmp != null) {
                float bw = bmp.getWidth(), bh = bmp.getHeight();
                float s = Math.max(b.width() / bw, b.height() / bh);
                int w = Math.round(b.width() / s), h = Math.round(b.height() / s);
                int x = (int) ((bw - w) / 2), y = (int) ((bh - h) / 2);
                src.set(x, y, x + w, y + h);
            }
            if (scrim != null && scrim.length >= 2) {
                shade.setShader(horizontal
                        ? new LinearGradient(b.left, 0, b.right, 0, scrim, null, Shader.TileMode.CLAMP)
                        : new LinearGradient(0, b.top, 0, b.bottom, scrim, null, Shader.TileMode.CLAMP));
            } else shade.setShader(null);
        }

        @Override
        public void draw(Canvas c) {
            int save = c.save();
            if (radius > 0) c.clipPath(clip);
            if (bmp != null) c.drawBitmap(bmp, src, dst, paint);
            else c.drawColor(Ui.pal.primary);
            if (shade.getShader() != null) c.drawRect(dst, shade);
            c.restoreToCount(save);
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        @Override
        public void getOutline(android.graphics.Outline o) {
            o.setRoundRect(getBounds(), radius);
        }
    }

    public static Drawable cover(Context c, int res, float radiusDp, int... scrimTopToBottom) {
        return new Cover(bitmap(c, res), Ui.dp(c, radiusDp), false, scrimTopToBottom);
    }

    public static Drawable coverH(Context c, int res, float radiusDp, int... scrimLeftToRight) {
        return new Cover(bitmap(c, res), Ui.dp(c, radiusDp), true, scrimLeftToRight);
    }

    private static Drawable clickable(Drawable d) {
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), d, null);
    }

    /** A plain rounded photo block of fixed height. */
    public static View photo(Context c, int res, int heightDp, float radiusDp) {
        View v = new View(c);
        v.setBackground(cover(c, res, radiusDp));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, heightDp)));
        v.setClipToOutline(true);
        return v;
    }

    /** Square rounded thumbnail. */
    public static View thumb(Context c, int res, int sizeDp) {
        View v = new View(c);
        v.setBackground(cover(c, res, 10));
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        return v;
    }

    /** Photo tile with a dark bottom scrim, emoji badge, title and subtitle (the home module grid). */
    public static LinearLayout tile(Context c, int res, String icon, String title, String sub, int color, View.OnClickListener l) {
        LinearLayout box = Ui.vbox(c);
        box.setGravity(Gravity.BOTTOM);
        box.setBackground(clickable(cover(c, res, 16, 0x10000000, 0x33000000, Ui.mix(color, Color.BLACK, 0.45f) & 0x00FFFFFF | 0xE6000000)));
        box.setElevation(Ui.dp(c, 3));
        box.setClipToOutline(true);
        Ui.pad(box, 12);
        box.setMinimumHeight(Ui.dp(c, 150));
        TextView badge = Ui.iconCircle(c, icon, color, 40);
        badge.setElevation(Ui.dp(c, 2));
        box.addView(badge);
        box.addView(Ui.space(c, 1, 6));
        TextView t = Ui.text(c, title, 18, Color.WHITE, true);
        t.setShadowLayer(6, 0, 1, 0xAA000000);
        box.addView(t);
        TextView s = Ui.text(c, sub, 12, 0xEEFFFFFF, false);
        s.setShadowLayer(4, 0, 1, 0x88000000);
        s.setMaxLines(2);
        s.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(s);
        box.setOnClickListener(l);
        return box;
    }

    /** Small portrait card for horizontal strips: photo on top, caption below. */
    public static LinearLayout card(Context c, int res, String title, String sub, int widthDp, View.OnClickListener l) {
        LinearLayout box = Ui.vbox(c);
        box.setBackground(Ui.ripple(Ui.roundStroke(Ui.pal.card, Ui.dp(c, 14), Ui.pal.line, Ui.dp(c, 1))));
        box.setClipToOutline(true);
        box.setElevation(Ui.dp(c, 1.5f));
        View p = new View(c);
        p.setBackground(cover(c, res, 0));
        box.addView(p, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, widthDp * 0.62f)));
        LinearLayout cap = Ui.vbox(c);
        cap.setPadding(Ui.dp(c, 8), Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 8));
        TextView t = Ui.text(c, title, 13, Ui.pal.text, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        cap.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.muted(c, sub);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            cap.addView(s);
        }
        box.addView(cap);
        box.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, widthDp), ViewGroup.LayoutParams.WRAP_CONTENT));
        if (l != null) box.setOnClickListener(l);
        box.setMinimumWidth(Ui.dp(c, widthDp));
        return box;
    }

    /** List row with a rounded photo thumbnail instead of an emoji. */
    public static LinearLayout row(Context c, int res, String title, String sub, String trailing, View.OnClickListener l) {
        LinearLayout r = Ui.listRow(c, null, title, sub, trailing, l);
        View th = thumb(c, res, 52);
        r.addView(th, 0);
        r.addView(Ui.space(c, 10, 1), 1);
        return r;
    }

    /** A wide photo banner with a left-to-right scrim and white text; returns the text column for extra content. */
    public static LinearLayout banner(Context c, int res, String title, String sub, int heightDp) {
        LinearLayout box = Ui.vbox(c);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(coverH(c, res, 16, 0xE6000000 | (Ui.pal.primaryDark & 0xFFFFFF), 0x99000000 | (Ui.pal.primaryDark & 0xFFFFFF), 0x00000000));
        box.setClipToOutline(true);
        box.setElevation(Ui.dp(c, 2));
        Ui.pad(box, 16);
        box.setMinimumHeight(Ui.dp(c, heightDp));
        TextView t = Ui.text(c, title, 20, Color.WHITE, true);
        t.setShadowLayer(6, 0, 1, 0x99000000);
        box.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.text(c, sub, 13, 0xF0FFFFFF, false);
            s.setShadowLayer(4, 0, 1, 0x88000000);
            box.addView(s);
        }
        return box;
    }

    /** Wraps a view so a photo overlay sits behind it (for headers and heroes). */
    public static FrameLayout layer(Context c, View front, int res) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(cover(c, res, 0));
        f.addView(front);
        return f;
    }

    // ------------------------------------------------------------------ picture choice

    private static String lc(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    /** Photo for a crop name. */
    public static int crop(String crop) {
        String s = lc(crop);
        if (s.contains("rice") || s.contains("paddy")) return R.drawable.img_crop_rice;
        if (s.contains("wheat")) return R.drawable.img_crop_wheat;
        if (s.contains("maize") || s.contains("corn")) return R.drawable.img_crop_maize;
        if (s.contains("tomato") || s.contains("vegetable")) return R.drawable.img_crop_tomato;
        if (s.contains("soy") || s.contains("bean")) return R.drawable.img_photo_early;
        if (s.contains("fallow") || s.contains("soil")) return R.drawable.img_crop_soil;
        return R.drawable.img_rice_field;
    }

    /** Photo for a knowledge category or article topic. */
    public static int topic(String category, String crop, String title) {
        String s = lc(category) + " " + lc(title);
        if (s.contains("blast")) return R.drawable.img_leaf_blast;
        if (s.contains("planthopper") || s.contains("hopper")) return R.drawable.img_pest_planthopper;
        if (s.contains("sheath")) return R.drawable.img_pest_sheath;
        if (s.contains("pest") || s.contains("disease") || s.contains("insect")) return R.drawable.img_cat_pests;
        if (s.contains("soil") || s.contains("fertil") || s.contains("nutri") || s.contains("nitrogen")) return R.drawable.img_cat_soil;
        if (s.contains("irrig") || s.contains("water")) return R.drawable.img_cat_irrigation;
        if (s.contains("harvest") || s.contains("storage") || s.contains("drying")) return R.drawable.img_cat_postharvest;
        if (s.contains("machin") || s.contains("operation") || s.contains("sprayer")) return R.drawable.img_cat_farmops;
        if (crop != null && !crop.isEmpty()) return crop(crop);
        return R.drawable.img_cat_crops;
    }

    /** Photo for a product in the materials exchange. */
    public static int product(String name, String category) {
        String s = lc(name) + " " + lc(category);
        if (s.contains("seed")) return s.contains("tray") ? R.drawable.img_p_tray : R.drawable.img_p_rice_seed;
        if (s.contains("tray") || s.contains("nursery")) return R.drawable.img_p_tray;
        if (s.contains("compost") || s.contains("organic") || s.contains("manure")) return R.drawable.img_p_compost;
        if (s.contains("npk") || s.contains("urea") || s.contains("fertil")) return R.drawable.img_p_npk;
        if (s.contains("insect") || s.contains("fungic") || s.contains("herbic") || s.contains("pestic")) return R.drawable.img_p_insecticide;
        if (s.contains("spray")) return R.drawable.img_p_sprayer;
        if (s.contains("drip") || s.contains("irrig") || s.contains("pipe")) return R.drawable.img_p_drip;
        if (s.contains("film") || s.contains("mulch") || s.contains("plastic")) return R.drawable.img_p_film;
        if (s.contains("storage") || s.contains("packag")) return R.drawable.img_cat_postharvest;
        if (s.contains("growth regul")) return R.drawable.img_photo_tiller;
        if (s.contains("machin") || s.contains("tool")) return R.drawable.img_p_sprayer;
        return R.drawable.img_cat_farmops;
    }

    /** Photo for a pest or disease name. */
    public static int pest(String name) {
        String s = lc(name);
        if (s.contains("blast")) return R.drawable.img_pest_blast;
        if (s.contains("hopper")) return R.drawable.img_pest_planthopper;
        if (s.contains("sheath")) return R.drawable.img_pest_sheath;
        return R.drawable.img_rice_disease;
    }
}
