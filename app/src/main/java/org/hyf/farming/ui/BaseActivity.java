package org.hyf.farming.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.hyf.farming.R;
import org.hyf.farming.core.Licensing;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Db;
import org.hyf.farming.data.Row;
import org.hyf.farming.screens.AccountActivity;
import org.hyf.farming.screens.DataBrowserActivity;
import org.hyf.farming.screens.ForecastActivity;
import org.hyf.farming.screens.HomeActivity;
import org.hyf.farming.screens.KnowledgeActivity;
import org.hyf.farming.screens.MaterialsActivity;
import org.hyf.farming.screens.MeasurementActivity;
import org.hyf.farming.screens.MyFarmActivity;
import org.hyf.farming.screens.QuestionActivity;
import org.hyf.farming.screens.ReferencesActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * Common screen frame: branded header (UI-03 guide bar), optional tab strip, scrolling content and bottom navigation.
 * Subclasses implement {@link #build(LinearLayout, int)} for the selected tab.
 */
public abstract class BaseActivity extends Activity {
    protected Db db;
    protected LinearLayout content;
    protected int tab = 0;
    private ScrollView scroll;
    private LinearLayout tabRow;
    private String appliedStamp;
    private TextView bellDot;

    protected abstract String screenTitle();
    protected String screenSubtitle() { return ""; }
    protected String screenIcon() { return "🌾"; }
    protected String[] tabs() { return null; }
    protected abstract void build(LinearLayout content, int tab);
    /** Bottom navigation key of this screen, see {@link #NAV}. */
    protected String navKey() { return ""; }
    protected boolean isHome() { return false; }
    /** Photo behind the header; screens pick one that matches their topic. */
    protected int headerImage() { return R.drawable.img_hdr_sunrise; }

    // key, icon, label, class
    protected static final Object[][] NAV = {
            {"home", "🏠", "Home", HomeActivity.class},
            {"forecast", "⛅", "Forecast", ForecastActivity.class},
            {"question", "💬", "Questions", QuestionActivity.class},
            {"browser", "📚", "Data", DataBrowserActivity.class},
            {"materials", "🛒", "Materials", MaterialsActivity.class},
            {"measure", "📷", "Measure", MeasurementActivity.class},
            {"references", "📖", "Library", ReferencesActivity.class},
    };

    // UI-06 home bottom navigation: knowledge, camera, farm, profile
    protected static final Object[][] HOME_NAV = {
            {"home", "🏠", "Home", HomeActivity.class},
            {"knowledge", "📘", "Knowledge", KnowledgeActivity.class},
            {"camera", "📷", "Camera", MeasurementActivity.class},
            {"farm", "🏡", "My Farm", MyFarmActivity.class},
            {"account", "👤", "Account", AccountActivity.class},
            {"help", "❓", "Help", AccountActivity.class},
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.apply(this);
        appliedStamp = Prefs.appearanceStamp(this);
        db = Db.get(this);
        Licensing.checkClock(this);
        if (b != null) tab = b.getInt("tab", 0);
        else tab = getIntent().getIntExtra("tab", 0);
        getWindow().setStatusBarColor(Ui.pal.primaryDark);
        getWindow().setNavigationBarColor(Color.WHITE);

        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.pal.bg);
        // Header and tab strip share one photo background with a theme-coloured scrim.
        LinearLayout top = Ui.vbox(this);
        int dark = Ui.pal.primaryDark & 0xFFFFFF;
        top.setBackground(Img.coverH(this, headerImage(), 0, 0xF2000000 | dark, 0xB3000000 | dark, 0x40000000 | dark));
        top.setElevation(Ui.dp(this, 4));
        top.addView(header());
        String[] t = tabs();
        if (t != null) {
            tabRow = Ui.hbox(this);
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 10));
            hs.addView(tabRow);
            top.addView(hs);
            renderTabs();
        }
        root.addView(top);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = Ui.vbox(this);
        content.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 16));
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        View grass = new View(this);
        grass.setBackground(Img.cover(this, R.drawable.img_grass_strip, 0, 0xFFFFFFFF & Ui.pal.bg, 0x00FFFFFF & Ui.pal.bg));
        root.addView(grass, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 14)));
        root.addView(bottomNav());
        setContentView(root);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Prefs.appearanceStamp(this).equals(appliedStamp)) {
            recreate();
            return;
        }
        refresh();
        updateBell();
    }

    /** Rebuilds the content of the current tab. */
    public void refresh() {
        content.removeAllViews();
        build(content, tab);
    }

    public void selectTab(int i) {
        tab = i;
        renderTabs();
        refresh();
        scroll.scrollTo(0, 0);
    }

    private void renderTabs() {
        if (tabRow == null) return;
        tabRow.removeAllViews();
        String[] t = tabs();
        for (int i = 0; i < t.length; i++) {
            final int idx = i;
            boolean on = i == tab;
            TextView v = Ui.text(this, t[i], 14, on ? Ui.pal.primaryDark : Color.WHITE, true);
            v.setBackground(Ui.ripple(on ? Ui.round(Color.WHITE, Ui.dp(this, 18)) : Ui.round(0x33FFFFFF, Ui.dp(this, 18))));
            v.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
            v.setOnClickListener(x -> selectTab(idx));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            tabRow.addView(v, p);
        }
    }

    // ------------------------------------------------------------------ header

    private View header() {
        LinearLayout h = Ui.vbox(this);
        h.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));

        LinearLayout bar = Ui.hbox(this);
        TextView lead = roundIcon(isHome() ? "☰" : "←");
        lead.setContentDescription(isHome() ? "Open menu" : "Back");
        lead.setOnClickListener(v -> {
            if (isHome()) onMenu();
            else finish();
        });
        bar.addView(lead);
        bar.addView(Ui.space(this, 8, 1));
        TextView logo = Ui.iconCircle(this, "🌾", 0xFF7CCB3C, 36);
        bar.addView(logo);
        bar.addView(Ui.space(this, 8, 1));
        LinearLayout brand = Ui.vbox(this);
        TextView name = Ui.text(this, "", 18, Color.WHITE, true);
        name.setText(android.text.Html.fromHtml("High-Yield <font color='#FFD54F'>Farming</font>", 0));
        name.setMaxLines(1);
        name.setAutoSizeTextTypeUniformWithConfiguration(13, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        name.setShadowLayer(4, 0, 1, 0x55000000);
        brand.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 26)));
        TextView tag = Ui.text(this, isHome() ? greeting() : "Intelligent Agricultural Platform", 11, 0xDDFFFFFF, false);
        tag.setSingleLine(true);
        tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
        brand.addView(tag);
        bar.addView(brand, Ui.weight(1));

        if (isHome()) {
            TextView search = roundIcon("🔍");
            search.setContentDescription("Search");
            search.setOnClickListener(v -> startActivity(new Intent(this, DataBrowserActivity.class).putExtra("focusSearch", true)));
            bar.addView(search);
            bar.addView(Ui.space(this, 6, 1));
        }
        FrameLayout bell = new FrameLayout(this);
        TextView bi = roundIcon("🔔");
        bi.setContentDescription("Notices");
        bell.addView(bi);
        bellDot = new TextView(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(Ui.RED);
        bellDot.setBackground(dot);
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(Ui.dp(this, 9), Ui.dp(this, 9), Gravity.TOP | Gravity.END);
        bell.addView(bellDot, dp);
        bi.setOnClickListener(v -> showNotices());
        bar.addView(bell);
        bar.addView(Ui.space(this, 6, 1));
        TextView gear = roundIcon("⚙️");
        gear.setContentDescription("Settings");
        gear.setOnClickListener(v -> startActivity(new Intent(this, AccountActivity.class).putExtra("tab", AccountActivity.TAB_PREFERENCES)));
        bar.addView(gear);
        h.addView(bar);
        if (isHome()) h.addView(insights());

        if (!isHome()) {
            LinearLayout t = Ui.hbox(this);
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
            TextView ic = Ui.iconCircle(this, screenIcon(), 0x40FFFFFF, 46);
            ic.setBackground(Ui.roundStroke(0x40FFFFFF, Ui.dp(this, 23), 0x80FFFFFF, Ui.dp(this, 1)));
            t.addView(ic);
            t.addView(Ui.space(this, 10, 1));
            LinearLayout tt = Ui.vbox(this);
            TextView title = Ui.text(this, screenTitle(), 24, Color.WHITE, true);
            title.setShadowLayer(4, 0, 1, 0x55000000);
            tt.addView(title);
            String sub = screenSubtitle();
            if (sub != null && !sub.isEmpty()) tt.addView(Ui.text(this, sub, 13, 0xEEFFFFFF, false));
            t.addView(tt, Ui.weight(1));
            h.addView(t);
        }
        return h;
    }

    private static String greeting() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        int hr = now.getHour();
        String g = hr < 5 ? "Good night" : hr < 12 ? "Good morning" : hr < 17 ? "Good afternoon" : "Good evening";
        return g + " · " + now.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.US));
    }

    /** Home: glass chips with the latest local sensor reading and today's forecast, each opening its screen. */
    private View insights() {
        LinearLayout row = Ui.hbox(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        Row r = db.row("SELECT * FROM readings ORDER BY ts DESC, id DESC LIMIT 1");
        Row f = db.row("SELECT * FROM forecasts WHERE day>=? ORDER BY day LIMIT 1", org.hyf.farming.core.Dates.today());
        if (r != null) {
            if (r.get("temperature") != null) row.addView(chip("🌡️", Ui.fmt(r.d("temperature")) + "°C", org.hyf.farming.screens.SensorsActivity.class));
            if (r.get("humidity") != null) row.addView(chip("💧", Ui.fmt(r.d("humidity")) + "%", org.hyf.farming.screens.SensorsActivity.class));
            if (r.get("soil_moisture") != null) row.addView(chip("🪴", "Soil " + Ui.fmt(r.d("soil_moisture")) + "%", org.hyf.farming.screens.SensorsActivity.class));
        }
        if (f != null) row.addView(chip("⛅", f.s("cond") + " " + Ui.fmt(f.d("lo")) + "–" + Ui.fmt(f.d("hi")) + "°", ForecastActivity.class));
        if (row.getChildCount() == 0) row.addView(chip("📡", "No local data yet", org.hyf.farming.screens.SensorsActivity.class));
        android.widget.HorizontalScrollView sc = new android.widget.HorizontalScrollView(this);
        sc.setHorizontalScrollBarEnabled(false);
        sc.addView(row);
        return sc;
    }

    private View chip(String icon, String text, Class<?> target) {
        TextView t = Ui.text(this, icon + " " + text, 12, Color.WHITE, true);
        t.setSingleLine(true);
        t.setBackground(Ui.ripple(Ui.roundStroke(0x33000000, Ui.dp(this, 14), 0x55FFFFFF, Ui.dp(this, 1))));
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
        t.setOnClickListener(v -> startActivity(new Intent(this, target)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView roundIcon(String s) {
        TextView t = Ui.icon(this, s, 17);
        t.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x33000000);
        t.setBackground(Ui.ripple(g));
        t.setLayoutParams(Ui.lp(Ui.dp(this, 38), Ui.dp(this, 38)));
        return t;
    }

    protected void onMenu() {}

    private void updateBell() {
        if (bellDot != null)
            bellDot.setVisibility(db.num("SELECT COUNT(*) FROM notices WHERE read=0") > 0 ? View.VISIBLE : View.GONE);
    }

    /** UI-07: local and imported notices, each with source and date. */
    protected void showNotices() {
        List<Row> rows = db.rows("SELECT * FROM notices ORDER BY date DESC, id DESC");
        LinearLayout box = Ui.form(this);
        if (rows.isEmpty()) box.addView(Ui.muted(this, "No notices."));
        for (Row r : rows) {
            box.addView(Ui.text(this, (r.b("read") ? "" : "● ") + r.s("title"), 15, Ui.pal.text, true));
            box.addView(Ui.muted(this, r.s("source") + " · " + r.s("date")));
            box.addView(Ui.body(this, r.s("body")));
            box.addView(Ui.divider(this));
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        Ui.dialog(this, "Notices").setView(sv).setPositiveButton("Close", null).show();
        db.exec("UPDATE notices SET read=1");
        updateBell();
    }

    // ------------------------------------------------------------------ bottom navigation

    private View bottomNav() {
        Object[][] items = isHome() ? HOME_NAV : NAV;
        LinearLayout nav = Ui.hbox(this);
        nav.setBackgroundColor(Color.WHITE);
        nav.setElevation(Ui.dp(this, 8));
        nav.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        for (Object[] it : items) {
            final String key = (String) it[0];
            final Class<?> cls = (Class<?>) it[3];
            boolean on = key.equals(navKey()) || (isHome() && key.equals("home"));
            boolean camera = key.equals("camera");
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            TextView ic;
            if (camera || on) {
                ic = Ui.iconCircle(this, (String) it[1], on ? Ui.pal.primary : Ui.pal.primaryDark, camera ? 48 : 36);
            } else {
                ic = Ui.icon(this, (String) it[1], 24);
                ic.setTextColor(Ui.pal.muted);
            }
            cell.addView(ic);
            TextView l = Ui.text(this, (String) it[2], 10, on ? Ui.pal.primaryDark : Ui.pal.muted, on);
            l.setGravity(Gravity.CENTER);
            l.setSingleLine(true);
            cell.addView(l);
            cell.setContentDescription((String) it[2]);
            cell.setBackground(Ui.ripple(Ui.round(0x00FFFFFF, 0)));
            cell.setOnClickListener(v -> {
                if (on && !camera) return;
                Intent i = new Intent(this, cls);
                if (camera) i.putExtra("tab", MeasurementActivity.TAB_IMAGE).putExtra("capture", true);
                if (key.equals("help")) i.putExtra("tab", AccountActivity.TAB_HELP);
                if (cls == HomeActivity.class) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(i);
                overridePendingTransition(0, 0);
            });
            nav.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return nav;
    }

    // ------------------------------------------------------------------ activity results

    public interface Result { void onResult(Intent data); }

    private final SparseArray<Result> pending = new SparseArray<>();
    private int nextCode = 100;

    /** Starts an activity (camera, document picker) and calls back with the data on RESULT_OK. */
    public void launch(Intent i, Result r) {
        int code = nextCode++;
        pending.put(code, r);
        try {
            startActivityForResult(i, code);
        } catch (Exception e) {
            pending.remove(code);
            Ui.toast(this, "No app on this device can handle this action.");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        Result r = pending.get(req);
        pending.remove(req);
        if (r != null && res == RESULT_OK) r.onResult(data);
    }

    // ------------------------------------------------------------------ helpers for subclasses

    protected List<View> list() { return new ArrayList<>(); }

    protected void open(Class<?> cls) { startActivity(new Intent(this, cls)); }

    protected void open(Class<?> cls, int tab) { startActivity(new Intent(this, cls).putExtra("tab", tab)); }

    /** Shows a license banner if the feature is not entitled (LIC-01); returns entitlement. */
    protected boolean licenseBanner(LinearLayout parent, String feature, String label) {
        if (Licensing.entitled(this, feature)) return true;
        TextView b = Ui.banner(this, "🔒 " + label + " is running in evaluation mode: no active license for this installation. "
                + "Import a signed .hyflicense file under My Account › License. Tap to open.", Ui.ORANGE);
        b.setOnClickListener(v -> open(AccountActivity.class, AccountActivity.TAB_LICENSE));
        parent.addView(b);
        return false;
    }
}
