package org.hyf.farming.screens;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.R;
import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;
import org.hyf.farming.ui.widget.Carousel;

import java.util.List;

/** UI-02: guide bar, introduction carousel, quotations, six-module grid, recent items and bottom navigation. */
public class HomeActivity extends BaseActivity {
    private Carousel carousel;
    private String quoteRegion = "Asia";

    // icon, title, subtitle, detail, tag, call to action
    private static final int[] SLIDE_IMG = {R.drawable.img_rice_field, R.drawable.img_hdr_forecast, R.drawable.img_photo_tiller,
            R.drawable.img_robot, R.drawable.img_hdr_market};
    private static final Class<?>[] SLIDE_GO = {KnowledgeActivity.class, ForecastActivity.class, MeasurementActivity.class,
            QuestionActivity.class, MaterialsActivity.class};

    private static final String[][] SLIDES = {
            {"🌾", "Grow Smarter, Harvest More", "Agricultural science & technology services that work fully offline.",
                    "High-Yield Farming brings the institute's knowledge base, a local assistant, scientific measurements, forecasts and a materials exchange to your phone. No internet connection or cloud account is needed. Updates arrive as signed packages through USB, SD card or an isolated network.",
                    "📴 OFFLINE EDITION", "Explore library"},
            {"⛅", "Plan With the Forecast", "Weather, crop stage and pest risk from your own sensors.",
                    "Forecasts combine imported institute bulletins with local sensor readings. Crop stage and pest risk are local estimates with their inputs and uncertainty shown, so you can judge them before acting.",
                    "📈 LOCAL ESTIMATES", "See forecast"},
            {"📷", "Measure in the Field", "Greenness, DGCI, leaf area and grain count from photos.",
                    "Measurement Studio turns camera images into colour indices, leaf area and grain counts. Results are saved with method, units, date and source. Methods stay marked experimental until they are validated for your crop and device.",
                    "📏 SMART MEASUREMENT", "Start measuring"},
            {"💬", "Ask Questions Anytime", "Local assistant with citations, plus expert consultation.",
                    "The built-in assistant answers from approved local sources and cites them. When the evidence is not enough, it says so. Expert requests are exported as packages and answered by the institute.",
                    "🤖 LOCAL AI", "Ask now"},
            {"🛒", "Exchange Materials", "Seeds, fertilizers, machinery and requests.",
                    "Browse the institute-approved catalog, register your products for approval and create purchase requests. Orders are confirmed only after institutional reconciliation.",
                    "🛒 MARKETPLACE", "Browse catalog"},
    };

    @Override protected String screenTitle() { return "Home"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_sunrise; }
    @Override protected boolean isHome() { return true; }
    @Override protected String navKey() { return "home"; }

    @Override
    protected void onResume() {
        super.onResume();
        if (carousel != null) carousel.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (carousel != null) carousel.stop();
    }

    @Override
    protected void build(LinearLayout c, int tab) {
        buildHero(c);

        // stats row
        List<View> stats = list();
        stats.add(Ui.stat(this, "🌱", Ui.fmt(db.num("SELECT COUNT(*) FROM articles")), "Knowledge Items", Ui.pal.primary));
        stats.add(Ui.stat(this, "🌾", Ui.fmt(db.num("SELECT COUNT(DISTINCT crop) FROM articles")), "Crop Profiles", Ui.GOLD));
        stats.add(Ui.stat(this, "🧠", "1", "Local AI Engine", Ui.BLUE));
        stats.add(Ui.stat(this, "🗺️", Ui.fmt(db.num("SELECT COUNT(*) FROM fields")), "Mapped Fields", Ui.TEAL));
        stats.add(Ui.stat(this, "💾", dbSize(), "Local Database", Ui.PURPLE));
        c.addView(Ui.grid(this, stats, Ui.cols(this, 5, 2)));

        // UI-06: six modules in two rows of three
        List<View> tiles = list();
        tiles.add(Img.tile(this, R.drawable.img_hdr_forecast, "⛅", "Forecast", "Weather, growth, pest & yield prediction", 0xFF1E88E5, v -> open(ForecastActivity.class)));
        tiles.add(Img.tile(this, R.drawable.img_robot, "🤖", "Question Service", "Local AI assistant, crop, pest & disease Q&A", 0xFF2E9D55, v -> open(QuestionActivity.class)));
        tiles.add(Img.tile(this, R.drawable.img_cat_crops, "📚", "Data Browser", "Knowledge, manuals & techniques", 0xFF6A4FC9, v -> open(DataBrowserActivity.class)));
        tiles.add(Img.tile(this, R.drawable.img_hdr_market, "🛒", "Materials Exchange", "Seeds, fertilizers, pesticides, machinery & requests", 0xFFEF7D1A, v -> open(MaterialsActivity.class)));
        tiles.add(Img.tile(this, R.drawable.img_photo_tiller, "📷", "Measurements", "Leaf, DGCI, grain count, leaf area & more", 0xFF138A8A, v -> open(MeasurementActivity.class)));
        tiles.add(Img.tile(this, R.drawable.img_hero_knowledge, "📖", "References", "Textbooks, journals, monographs & library", 0xFF3E7D32, v -> open(ReferencesActivity.class)));
        c.addView(Ui.grid(this, tiles, Ui.cols(this, 3, 2)));

        LinearLayout pair = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        pair.setGravity(Gravity.TOP);
        LinearLayout left = Ui.vbox(this), right = Ui.vbox(this);
        if (Ui.wide(this)) {
            pair.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
            pair.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            pair.addView(left);
            pair.addView(right);
        }
        c.addView(pair);

        // five recent items
        LinearLayout recent = Ui.section(left, "🕒", "Recently Viewed", "View All", v -> open(DataBrowserActivity.class, DataBrowserActivity.TAB_HISTORY));
        List<Row> hist = db.rows("SELECT * FROM history ORDER BY id DESC LIMIT 5");
        if (hist.isEmpty()) {
            List<Row> top = db.rows("SELECT id, title, category FROM articles ORDER BY year DESC, id LIMIT 5");
            recent.addView(Ui.muted(this, "Nothing viewed yet. Suggested reading:"));
            for (Row r : top) recent.addView(Img.row(this, Img.topic(r.s("category"), null, r.s("title")), r.s("title"), r.s("category"), null, v -> ArticleActivity.open(this, r.l("id"))));
        } else for (Row r : hist) {
            recent.addView(Img.row(this, r.s("kind").equals("article") ? Img.topic(null, null, r.s("title")) : R.drawable.img_hero_knowledge, r.s("title"), r.s("ts"), null, v -> {
                if (r.s("kind").equals("article")) ArticleActivity.open(this, Long.parseLong(r.s("ref_id")));
                else open(ReferencesActivity.class);
            }));
        }

        // field tools
        LinearLayout tools = Ui.section(right, "🛠️", "Field Tools", null, null);
        List<View> tl = list();
        tl.add(tool("📍", "GIS Map", v -> open(GisMapActivity.class)));
        tl.add(tool("📡", "Sensors", v -> open(SensorsActivity.class)));
        tl.add(tool("📅", "Crop Diary", v -> open(CropDiaryActivity.class)));
        tl.add(tool("🧮", "Calculator", v -> calculator()));
        tl.add(tool("📥", "Data Import", v -> open(DataExchangeActivity.class, DataExchangeActivity.TAB_IMPORT)));
        tl.add(tool("📤", "Data Export", v -> open(DataExchangeActivity.class, DataExchangeActivity.TAB_EXPORT)));
        tools.addView(Ui.grid(this, tl, 3));

        // UI-05: quotations grouped by region with copy
        LinearLayout q = Ui.section(c, "❝", "Quotations", null, null);
        List<View> chips = list();
        for (String reg : new String[]{"Asia", "Europe", "Other regions"}) {
            chips.add(Ui.toggle(this, reg, reg.equals(quoteRegion), v -> {
                quoteRegion = reg;
                refresh();
            }));
        }
        q.addView(Ui.strip(this, chips));
        for (Row r : db.rows("SELECT * FROM quotes WHERE region=? ORDER BY id", quoteRegion)) {
            LinearLayout row = Ui.hbox(this);
            row.setGravity(Gravity.TOP);
            row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            LinearLayout t = Ui.vbox(this);
            TextView qt = Ui.text(this, "“" + r.s("text") + "”", 14, Ui.pal.text, false);
            qt.setTypeface(Ui.face, android.graphics.Typeface.ITALIC);
            t.addView(qt);
            t.addView(Ui.muted(this, "— " + r.s("author") + ", " + r.s("source") + " (" + r.s("year") + ")"));
            row.addView(t, Ui.weight(1));
            TextView copy = Ui.text(this, "Copy", 12, Ui.BLUE, true);
            copy.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            copy.setOnClickListener(v -> Ui.copy(this, "quote", "\"" + r.s("text") + "\" - " + r.s("author") + ", " + r.s("source") + " (" + r.s("year") + ")"));
            row.addView(copy);
            q.addView(row);
        }
    }

    private String dbSize() {
        long b = getDatabasePath(org.hyf.farming.data.Db.NAME).length();
        return b > 1 << 20 ? Ui.fmt(b / 1048576.0) + " MB" : Ui.fmt(b / 1024.0) + " KB";
    }

    private View tool(String icon, String label, View.OnClickListener l) {
        LinearLayout b = Ui.vbox(this);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.ripple(Ui.roundStroke(Ui.pal.primaryLight, Ui.dp(this, 12), Ui.pal.line, 1)));
        Ui.pad(b, 10);
        b.addView(Ui.icon(this, icon, 26));
        TextView t = Ui.text(this, label, 12, Ui.pal.text, true);
        t.setGravity(Gravity.CENTER);
        b.addView(t);
        b.setOnClickListener(l);
        return b;
    }

    // ------------------------------------------------------------------ UI-04 carousel

    private void buildHero(LinearLayout c) {
        int keep = carousel == null ? 0 : carousel.current();
        if (carousel != null) carousel.stop();
        carousel = new Carousel(this, Ui.wide(this) ? 250 : 230);
        for (int i = 0; i < SLIDES.length; i++) {
            final int idx = i;
            String[] s = SLIDES[i];
            carousel.addPage(SLIDE_IMG[i], s[0], s[4], s[1], s[2], s[5],
                    v -> open(SLIDE_GO[idx]), v -> slideDetail(idx));
        }
        c.addView(carousel);
        carousel.go(keep, false);
        if (!isFinishing() && hasWindowFocus()) carousel.start();
    }

    private void slideDetail(int slide) {
        carousel.stop();
        String[] s = SLIDES[slide];
        LinearLayout f = Ui.form(this);
        f.addView(Img.photo(this, SLIDE_IMG[slide], 160, 12));
        f.addView(Ui.space(this, 1, 8));
        f.addView(Ui.text(this, s[2], 14, Ui.pal.muted, true));
        f.addView(Ui.space(this, 1, 6));
        f.addView(Ui.body(this, s[3]));
        Ui.dialog(this, s[1]).setView(f)
                .setPositiveButton(SLIDES[slide][5], (d, w) -> open(SLIDE_GO[slide]))
                .setNegativeButton("Close", null)
                .setNeutralButton("Full view", (d, w) -> {
                    Dialog full = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
                    LinearLayout box = Ui.vbox(this);
                    box.setGravity(Gravity.CENTER);
                    box.setBackground(Img.cover(this, SLIDE_IMG[slide], 0, 0x99000000, 0xCC082E16));
                    Ui.pad(box, 28);
                    box.addView(Ui.icon(this, s[0], 96));
                    TextView t = Ui.text(this, s[1], 28, Color.WHITE, true);
                    t.setGravity(Gravity.CENTER);
                    box.addView(t);
                    TextView b = Ui.text(this, s[3], 16, Color.WHITE, false);
                    b.setGravity(Gravity.CENTER);
                    box.addView(b);
                    box.addView(Ui.space(this, 1, 20));
                    box.addView(Ui.button(this, "Close", 0x55000000, x -> full.dismiss()));
                    full.setContentView(box);
                    full.show();
                })
                .setOnDismissListener(d -> carousel.start())
                .show();
    }

    // ------------------------------------------------------------------ UI-03 drawer

    @Override
    protected void onMenu() {
        Dialog d = new Dialog(this, android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout box = Ui.vbox(this);
        box.setBackgroundColor(Color.WHITE);
        LinearLayout head = Ui.vbox(this);
        head.setBackground(Img.coverH(this, R.drawable.img_hdr_sunrise, 0, 0xF0000000 | (Ui.pal.primaryDark & 0xFFFFFF), 0x60000000 | (Ui.pal.primaryDark & 0xFFFFFF)));
        Ui.pad(head, 18);
        head.addView(Ui.iconCircle(this, "🌾", 0xFF7CCB3C, 52));
        head.addView(Ui.text(this, Prefs.str(this, "name", "Guest user"), 18, Color.WHITE, true));
        head.addView(Ui.text(this, "Machine No. " + Prefs.installationId(this), 13, 0xEEFFFFFF, false));
        box.addView(head);
        Object[][] items = {
                {"👤", Prefs.registered(this) ? "My Account" : "Login / Register", (Runnable) () -> open(AccountActivity.class)},
                {"📰", "News & Notices", (Runnable) this::showNotices},
                {"💬", "My Questions", (Runnable) () -> open(QuestionActivity.class, QuestionActivity.TAB_HISTORY)},
                {"📏", "My Measurements", (Runnable) () -> open(MeasurementActivity.class, MeasurementActivity.TAB_RECORDS)},
                {"🏡", "My Farm", (Runnable) () -> open(MyFarmActivity.class)},
                {"📅", "Crop Diary", (Runnable) () -> open(CropDiaryActivity.class)},
                {"🔄", "Data Import / Export / Backup", (Runnable) () -> open(DataExchangeActivity.class)},
                {"⚙️", "Settings", (Runnable) () -> open(AccountActivity.class, AccountActivity.TAB_PREFERENCES)},
                {"✍️", "Feedback", (Runnable) () -> open(AccountActivity.class, AccountActivity.TAB_HELP)},
                {"❓", "Help", (Runnable) () -> open(AccountActivity.class, AccountActivity.TAB_HELP)},
        };
        for (Object[] it : items) {
            LinearLayout r = Ui.listRow(this, (String) it[0], (String) it[1], null, null, v -> {
                d.dismiss();
                ((Runnable) it[2]).run();
            });
            r.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
            box.addView(r);
        }
        box.addView(Ui.divider(this));
        TextView contact = Ui.muted(this, AccountActivity.INSTITUTE_CONTACT);
        contact.setPadding(Ui.dp(this, 18), Ui.dp(this, 4), Ui.dp(this, 18), Ui.dp(this, 18));
        box.addView(contact);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        d.setContentView(sv);
        Window w = d.getWindow();
        if (w != null) {
            w.setGravity(Gravity.START);
            w.setLayout(Math.min(Ui.dp(this, 320), (int) (getResources().getDisplayMetrics().widthPixels * 0.85)), WindowManager.LayoutParams.MATCH_PARENT);
        }
        d.show();
    }

    // ------------------------------------------------------------------ calculator

    private void calculator() {
        LinearLayout f = Ui.form(this);
        f.addView(Ui.muted(this, "Fertilizer product needed for a target nutrient rate."));
        EditText rate = Ui.number(this, "Target nutrient rate (kg/ha), e.g. 46", null);
        EditText pct = Ui.number(this, "Nutrient content of product (%), e.g. 46 for urea", null);
        EditText area = Ui.number(this, "Area (ha)", "1");
        TextView out = Ui.text(this, "", 15, Ui.pal.primaryDark, true);
        f.addView(rate);
        f.addView(pct);
        f.addView(area);
        f.addView(out);
        android.app.AlertDialog dlg = Ui.dialog(this, "🧮 Fertilizer Calculator").setView(f)
                .setPositiveButton("Calculate", null).setNegativeButton("Close", null).create();
        dlg.setOnShowListener(x -> dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                double r = Double.parseDouble(rate.getText().toString());
                double p = Double.parseDouble(pct.getText().toString());
                double a = Double.parseDouble(area.getText().toString());
                if (p <= 0 || p > 100 || r < 0 || a <= 0) throw new NumberFormatException();
                double perHa = r / (p / 100.0);
                out.setText("Product: " + Ui.fmt(perHa) + " kg/ha × " + Ui.fmt(a) + " ha = " + Ui.fmt(perHa * a) + " kg");
            } catch (NumberFormatException e) {
                out.setText("Enter valid numbers (content 1-100%, area > 0).");
            }
        }));
        dlg.show();
    }
}
