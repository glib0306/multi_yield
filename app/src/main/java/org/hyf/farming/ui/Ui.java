package org.hyf.farming.ui;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.hyf.farming.core.Palette;
import org.hyf.farming.core.Prefs;

import java.util.List;

/** Small programmatic view toolkit so every screen follows the selected theme, font and size (UI-07). */
public final class Ui {
    private Ui() {}

    public static Palette pal = Palette.ALL[0];
    public static Typeface face = Typeface.SANS_SERIF;
    public static float scale = 1f;

    public static final int BLUE = 0xFF1A73E8, ORANGE = 0xFFF57C00, PURPLE = 0xFF7B1FA2, RED = 0xFFD93025,
            GOLD = 0xFFF9B900, GREY = 0xFF9AA5A0, TEAL = 0xFF00897B, WHITE = 0xFFFFFFFF, BROWN = 0xFF8D6E63;

    public static void apply(Context c) {
        pal = Palette.ALL[Prefs.theme(c)];
        scale = Prefs.SIZE_SCALE[Prefs.size(c)];
        switch (Prefs.font(c)) {
            case 1: face = Typeface.SERIF; break;
            case 2: face = Typeface.create("sans-serif-condensed", Typeface.NORMAL); break;
            case 3: face = Typeface.MONOSPACE; break;
            default: face = Typeface.SANS_SERIF;
        }
    }

    // ------------------------------------------------------------------ basics

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static boolean wide(Context c) {
        return c.getResources().getConfiguration().screenWidthDp >= 600;
    }

    public static int cols(Context c, int wideCols, int narrowCols) {
        return wide(c) ? wideCols : narrowCols;
    }

    public static int mix(int color, int other, float f) {
        int r = (int) (Color.red(color) * (1 - f) + Color.red(other) * f);
        int g = (int) (Color.green(color) * (1 - f) + Color.green(other) * f);
        int b = (int) (Color.blue(color) * (1 - f) + Color.blue(other) * f);
        return Color.argb(Color.alpha(color), r, g, b);
    }

    public static int light(int color) { return mix(color, Color.WHITE, 0.86f); }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundStroke(int color, float radiusPx, int stroke, int strokePx) {
        GradientDrawable g = round(color, radiusPx);
        g.setStroke(strokePx, stroke);
        return g;
    }

    public static GradientDrawable gradient(float radiusPx, int... colors) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x33000000), content, null);
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static <T extends View> T margins(T v, int l, int t, int r, int b) {
        Context c = v.getContext();
        ViewGroup.LayoutParams p = v.getLayoutParams();
        LinearLayout.LayoutParams lp = p instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) p : fill();
        lp.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        v.setLayoutParams(lp);
        return v;
    }

    public static <T extends View> T pad(T v, int dpAll) {
        int p = dp(v.getContext(), dpAll);
        v.setPadding(p, p, p, p);
        return v;
    }

    // ------------------------------------------------------------------ text

    /**
     * TextView that renders emoji keys as tinted Material icons (see {@link Icons}). The icons follow the text colour
     * and size, and are re-tinted when either changes.
     */
    public static class IconText extends TextView {
        private CharSequence raw;
        private boolean ready;

        public IconText(Context c) {
            super(c);
            ready = true;
        }

        @Override
        public void setText(CharSequence text, BufferType type) {
            raw = text;
            if (!ready || text == null || text instanceof android.text.Spanned) {
                super.setText(text, type);
                return;
            }
            super.setText(Icons.inline(getContext(), text, getTextSize(), getCurrentTextColor()), type);
        }

        @Override
        public void setTextColor(int color) {
            super.setTextColor(color);
            if (ready && raw != null && !(raw instanceof android.text.Spanned)) setText(raw);
        }

        @Override
        public void setTextSize(float size) {
            super.setTextSize(size);
            if (ready && raw != null && !(raw instanceof android.text.Spanned)) setText(raw);
        }
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new IconText(c);
        t.setTextSize(sp * scale);
        t.setTextColor(color);
        t.setTypeface(face, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setText(s);
        return t;
    }

    public static TextView title(Context c, CharSequence s) { return text(c, s, 16, pal.text, true); }
    public static TextView body(Context c, CharSequence s) { return text(c, s, 14, pal.text, false); }
    public static TextView muted(Context c, CharSequence s) { return text(c, s, 12, pal.muted, false); }

    /** A Material icon (given by its emoji key) in the theme colour; call setTextColor to re-tint it. */
    public static TextView icon(Context c, String emoji, float sp) {
        TextView t = new IconText(c);
        t.setTextSize(sp * 0.85f);
        t.setTextColor(pal.primary);
        t.setText(emoji);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView iconCircle(Context c, String emoji, int bg, int sizeDp) {
        TextView t = icon(c, emoji, sizeDp * 0.5f);
        t.setTextColor(Icons.dark(bg) ? WHITE : pal.primaryDark);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(bg);
        t.setBackground(g);
        t.setLayoutParams(lp(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    public static TextView chip(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 12, fg, true);
        t.setBackground(round(bg, dp(c, 12)));
        t.setPadding(dp(c, 10), dp(c, 3), dp(c, 10), dp(c, 3));
        t.setSingleLine(true);
        return t;
    }

    // ------------------------------------------------------------------ containers

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static View space(Context c, int w, int h) {
        View v = new View(c);
        v.setLayoutParams(lp(dp(c, w), dp(c, h)));
        return v;
    }

    public static View grow(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(pal.line);
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1) / 2 + 1));
        p.setMargins(0, dp(c, 6), 0, dp(c, 6));
        v.setLayoutParams(p);
        return v;
    }

    /** A white rounded card with a soft outline. */
    public static LinearLayout card(Context c) {
        LinearLayout l = vbox(c);
        l.setBackground(roundStroke(pal.card, dp(c, 14), pal.line, dp(c, 1)));
        l.setElevation(dp(c, 1.5f));
        pad(l, 12);
        LinearLayout.LayoutParams p = fill();
        p.setMargins(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));
        l.setLayoutParams(p);
        return l;
    }

    /** Adds a card with an icon title row (and optional action link) to parent; returns the card. */
    public static LinearLayout section(LinearLayout parent, String icon, String title, String action, View.OnClickListener l) {
        Context c = parent.getContext();
        LinearLayout card = card(c);
        LinearLayout head = hbox(c);
        if (icon != null) {
            TextView i = icon(c, icon, 18);
            i.setPadding(0, 0, dp(c, 8), 0);
            head.addView(i);
        }
        TextView t = title(c, title);
        head.addView(t, weight(1));
        if (action != null) {
            TextView a = text(c, action + " ›", 13, Ui.BLUE, false);
            a.setOnClickListener(l);
            a.setPadding(dp(c, 8), dp(c, 4), 0, dp(c, 4));
            head.addView(a);
        }
        card.addView(head);
        card.addView(space(c, 1, 6));
        parent.addView(card);
        return card;
    }

    /** Lays out cells in rows of n equal columns. */
    public static LinearLayout grid(Context c, List<View> cells, int n) {
        LinearLayout box = vbox(c);
        LinearLayout row = null;
        for (int i = 0; i < cells.size(); i++) {
            if (i % n == 0) {
                row = hbox(c);
                row.setGravity(Gravity.TOP);
                box.addView(row, fill());
            }
            View v = cells.get(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            p.setMargins(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
            row.addView(v, p);
        }
        if (row != null) {
            int rem = cells.size() % n;
            if (rem != 0) for (int i = rem; i < n; i++) {
                View v = new View(c);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1f);
                p.setMargins(dp(c, 4), 0, dp(c, 4), 0);
                row.addView(v, p);
            }
        }
        return box;
    }

    /** Horizontal scrolling strip of views. */
    public static HorizontalScrollView strip(Context c, List<View> items) {
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox(c);
        for (View v : items) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMargins(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
            row.addView(v, p);
        }
        hs.addView(row);
        return hs;
    }

    // ------------------------------------------------------------------ widgets

    public static TextView button(Context c, String s, int bg, View.OnClickListener l) {
        TextView t = text(c, s, 14, WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(round(bg, dp(c, 22))));
        t.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        t.setOnClickListener(l);
        t.setElevation(dp(c, 1));
        return t;
    }

    public static TextView outline(Context c, String s, View.OnClickListener l) {
        TextView t = text(c, s, 14, pal.text, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(roundStroke(pal.card, dp(c, 22), pal.line, dp(c, 1))));
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        t.setOnClickListener(l);
        return t;
    }

    /** A toggle chip, filled with the primary colour when selected. */
    public static TextView toggle(Context c, String s, boolean on, View.OnClickListener l) {
        TextView t = text(c, s, 13, on ? WHITE : pal.text, on);
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(on ? round(pal.primary, dp(c, 16)) : roundStroke(pal.card, dp(c, 16), pal.line, dp(c, 1))));
        t.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        t.setOnClickListener(l);
        t.setSingleLine(true);
        return t;
    }

    public static LinearLayout buttonRow(Context c, View... buttons) {
        LinearLayout r = hbox(c);
        for (View b : buttons) {
            LinearLayout.LayoutParams p = weight(1);
            p.setMargins(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
            if (b instanceof TextView && buttons.length >= 3) {
                // equal-width buttons: keep icon and label on one line
                TextView t = (TextView) b;
                t.setMaxLines(1);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setPadding(dp(c, 6), t.getPaddingTop(), dp(c, 6), t.getPaddingBottom());
            }
            r.addView(b, p);
        }
        return r;
    }

    /** Stat tile: icon, value, label on a tinted background. */
    /**
     * Stat card: white card washed with the tint, gradient icon badge, value that shrinks to fit (never "…"),
     * small uppercase label and an accent bar.
     */
    public static LinearLayout stat(Context c, String icon, String value, String label, int tint) {
        LinearLayout box = vbox(c);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{WHITE, WHITE, mix(tint, WHITE, 0.88f)});
        bg.setCornerRadius(dp(c, 18));
        bg.setStroke(dp(c, 1), mix(tint, WHITE, 0.82f));
        box.setBackground(bg);
        box.setElevation(dp(c, 2));
        box.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 10));

        LinearLayout top = hbox(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView i = icon(c, icon, 19);
        i.setTextColor(WHITE);
        i.setGravity(Gravity.CENTER);
        i.setBackground(gradient(dp(c, 12), mix(tint, Color.BLACK, 0.12f), mix(tint, WHITE, 0.3f)));
        i.setElevation(dp(c, 2));
        top.addView(i, new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
        top.addView(grow(c));
        View bar = new View(c);
        bar.setBackground(round(mix(tint, WHITE, 0.45f), dp(c, 2)));
        top.addView(bar, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 4)));
        box.addView(top);

        TextView v = text(c, value, 22, mix(tint, Color.BLACK, 0.55f), true);
        v.setMaxLines(1);
        v.setAutoSizeTextTypeUniformWithConfiguration(11, 24, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 32));
        vl.topMargin = dp(c, 8);
        box.addView(v, vl);
        TextView l = text(c, label.toUpperCase(java.util.Locale.ROOT), 10, pal.muted, true);
        l.setLetterSpacing(0.07f);
        l.setMaxLines(2);
        box.addView(l);
        box.setContentDescription(label + ": " + value);
        return box;
    }

    /** Large coloured module tile used on the home screen. */
    public static LinearLayout tile(Context c, String icon, String title, String sub, int color, View.OnClickListener l) {
        LinearLayout box = vbox(c);
        box.setBackground(ripple(gradient(dp(c, 16), mix(color, Color.BLACK, 0.12f), mix(color, Color.WHITE, 0.15f))));
        box.setElevation(dp(c, 3));
        pad(box, 14);
        TextView ti = icon(c, icon, 34);
        ti.setTextColor(WHITE);
        box.addView(ti, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView t = text(c, title, 18, WHITE, true);
        t.setShadowLayer(4, 0, 1, 0x66000000);
        box.addView(t);
        TextView s = text(c, sub, 12, 0xEEFFFFFF, false);
        box.addView(s);
        box.setOnClickListener(l);
        box.setMinimumHeight(dp(c, 120));
        return box;
    }

    public static LinearLayout kv(Context c, String k, String v) {
        LinearLayout r = hbox(c);
        r.setPadding(0, dp(c, 3), 0, dp(c, 3));
        TextView a = text(c, k, 13, pal.muted, false);
        TextView b = text(c, v, 13, pal.text, true);
        b.setGravity(Gravity.END);
        r.addView(a, weight(1));
        r.addView(b, weight(1.3f));
        return r;
    }

    /** Simple table; weights may be null for equal columns. */
    public static LinearLayout table(Context c, String[] head, List<String[]> rows, float[] weights, RowClick click) {
        LinearLayout box = vbox(c);
        LinearLayout h = hbox(c);
        h.setBackground(round(pal.primaryLight, dp(c, 8)));
        h.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));
        for (int i = 0; i < head.length; i++)
            h.addView(text(c, head[i], 12, pal.text, true), weight(weights == null ? 1 : weights[i]));
        box.addView(h);
        for (int r = 0; r < rows.size(); r++) {
            final int idx = r;
            LinearLayout line = hbox(c);
            line.setPadding(dp(c, 6), dp(c, 7), dp(c, 6), dp(c, 7));
            String[] cells = rows.get(r);
            for (int i = 0; i < head.length; i++) {
                String v = i < cells.length ? cells[i] : "";
                line.addView(text(c, v, 13, pal.text, false), weight(weights == null ? 1 : weights[i]));
            }
            if (click != null) {
                line.setBackground(ripple(round(r % 2 == 1 ? 0xFFF6FAF7 : pal.card, 0)));
                line.setOnClickListener(v -> click.onRow(idx));
            } else if (r % 2 == 1) line.setBackgroundColor(0xFFF6FAF7);
            box.addView(line);
        }
        if (rows.isEmpty()) box.addView(pad(muted(c, "No records."), 8));
        return box;
    }

    public interface RowClick { void onRow(int index); }

    /** List row: leading icon, title + subtitle, trailing text, optional click. */
    public static LinearLayout listRow(Context c, String icon, String title, String sub, String trailing, View.OnClickListener l) {
        LinearLayout r = hbox(c);
        r.setPadding(dp(c, 4), dp(c, 8), dp(c, 4), dp(c, 8));
        if (icon != null) {
            TextView i = iconCircle(c, icon, pal.primaryLight, 38);
            r.addView(i);
            r.addView(space(c, 10, 1));
        }
        LinearLayout t = vbox(c);
        TextView tt = text(c, title, 14, pal.text, true);
        t.addView(tt);
        if (sub != null && !sub.isEmpty()) {
            TextView s = muted(c, sub);
            s.setMaxLines(3);
            s.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(s);
        }
        r.addView(t, weight(1));
        if (trailing != null) {
            TextView tr = text(c, trailing, 12, pal.muted, false);
            tr.setPadding(dp(c, 6), 0, 0, 0);
            r.addView(tr);
        }
        if (l != null) {
            r.setBackground(ripple(round(0x00FFFFFF, dp(c, 8))));
            r.setOnClickListener(l);
            TextView chev = text(c, "›", 20, pal.muted, false);
            chev.setPadding(dp(c, 6), 0, 0, 0);
            r.addView(chev);
        }
        return r;
    }

    public static EditText input(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        if (value != null) e.setText(value);
        e.setTextSize(14 * scale);
        e.setTypeface(face);
        e.setTextColor(pal.text);
        e.setBackground(roundStroke(pal.card, dp(c, 10), pal.line, dp(c, 1)));
        e.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        LinearLayout.LayoutParams p = fill();
        p.setMargins(0, dp(c, 4), 0, dp(c, 4));
        e.setLayoutParams(p);
        return e;
    }

    public static EditText number(Context c, String hint, String value) {
        EditText e = input(c, hint, value);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    public static EditText password(Context c, String hint) {
        EditText e = input(c, hint, null);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    /** A notice strip, e.g. for sample data, stale forecasts or missing licenses. */
    public static TextView banner(Context c, String s, int color) {
        TextView t = text(c, s, 12, mix(color, 0xFF000000, 0.35f), false);
        t.setBackground(roundStroke(light(color), dp(c, 10), mix(color, WHITE, 0.5f), dp(c, 1)));
        t.setPadding(dp(c, 10), dp(c, 7), dp(c, 10), dp(c, 7));
        LinearLayout.LayoutParams p = fill();
        p.setMargins(dp(c, 6), dp(c, 4), dp(c, 6), dp(c, 4));
        t.setLayoutParams(p);
        return t;
    }

    public static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    public static void copy(Context c, String label, String s) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, s));
        toast(c, "Copied");
    }

    public static AlertDialog.Builder dialog(Context c, String title) {
        TextView t = text(c, title, 20, pal.text, true);
        t.setPadding(dp(c, 22), dp(c, 18), dp(c, 22), dp(c, 4));
        return new AlertDialog.Builder(c, android.R.style.Theme_Material_Light_Dialog_Alert).setCustomTitle(t);
    }

    public static void info(Context c, String title, String msg) {
        dialog(c, title).setMessage(msg).setPositiveButton("OK", null).show();
    }

    /** A padded vertical form container for dialogs. */
    public static LinearLayout form(Context c) {
        LinearLayout f = vbox(c);
        f.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), dp(c, 4));
        return f;
    }

    public static String fmt(double v) {
        if (Math.abs(v - Math.round(v)) < 1e-9) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    public static String fmt2(double v) { return String.format(java.util.Locale.US, "%.2f", v); }

    public static String money(double v) { return String.format(java.util.Locale.US, "$%.2f", v); }
}
