package org.hyf.farming.screens;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.core.Dates;
import org.hyf.farming.data.Agro;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.R;
import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;
import org.hyf.farming.ui.widget.DonutView;
import org.hyf.farming.ui.widget.LineChartView;
import org.hyf.farming.ui.widget.TimelineView;

import java.time.LocalDate;
import java.util.List;

/** Crop Diary: per-field growth records, activities and progress against the expected stage curve. */
public class CropDiaryActivity extends BaseActivity {
    private String fieldId;

    @Override protected String screenTitle() { return "Crop Diary"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_rice_panicle; }
    @Override protected String screenSubtitle() { return "Field Activities, Growth Records and Farm Logs"; }
    @Override protected String screenIcon() { return "📅"; }
    @Override protected String[] tabs() { return new String[]{"🏠 Overview", "📝 Diary Entries", "📏 Growth Records"}; }

    @Override
    protected void onCreate(android.os.Bundle b) {
        fieldId = getIntent().getStringExtra("field");
        super.onCreate(b);
        if (fieldId == null) {
            Row f = db.row("SELECT id FROM fields WHERE planting_date IS NOT NULL ORDER BY id LIMIT 1");
            fieldId = f == null ? "F-01" : f.s("id");
        }
    }

    @Override
    protected void build(LinearLayout c, int tab) {
        if (fieldId == null) return;
        Row f = db.row("SELECT * FROM fields WHERE id=?", fieldId);
        LinearLayout sel = Ui.hbox(this);
        sel.addView(Ui.text(this, "Season: " + Dates.season(LocalDate.now()), 14, Ui.pal.text, true), Ui.weight(1));
        TextView pick = Ui.outline(this, "Field: " + (f == null ? fieldId : f.s("id") + " (" + f.s("crop") + ", " + Ui.fmt(f.d("area")) + " ha)") + " ▾", v -> pickField());
        sel.addView(pick);
        c.addView(Ui.margins(sel, 8, 4, 8, 4));
        if (f == null) {
            c.addView(Ui.banner(this, "Field not found.", Ui.RED));
            return;
        }
        switch (tab) {
            case 1: entries(c, f, false); break;
            case 2: growth(c, f); break;
            default: overview(c, f);
        }
    }

    private void pickField() {
        List<Row> fs = db.rows("SELECT id, crop FROM fields ORDER BY id");
        String[] names = new String[fs.size()];
        for (int i = 0; i < names.length; i++) names[i] = fs.get(i).s("id") + " · " + fs.get(i).s("crop");
        Ui.dialog(this, "Choose field").setItems(names, (d, w) -> {
            fieldId = fs.get(w).s("id");
            refresh();
        }).show();
    }

    private void overview(LinearLayout c, Row f) {
        boolean planted = !f.s("planting_date").isEmpty();
        Agro.Stages st = Agro.stages(f.s("crop"));
        long dap = planted ? Dates.daysSince(f.s("planting_date")) : 0;
        int idx = st.index(dap);

        LinearLayout head = Ui.card(this);
        LinearLayout hr = Ui.hbox(this);
        View cropPic = Img.thumb(this, f.s("crop").equalsIgnoreCase("Rice") ? R.drawable.img_rice_panicle : Img.crop(f.s("crop")), 84);
        cropPic.setClipToOutline(true);
        hr.addView(cropPic);
        hr.addView(Ui.space(this, 12, 1));
        LinearLayout ht = Ui.vbox(this);
        ht.addView(Ui.text(this, f.s("crop"), 24, Ui.pal.text, true));
        ht.addView(Ui.muted(this, f.s("name")));
        hr.addView(ht, Ui.weight(1));
        LinearLayout meta = Ui.vbox(this);
        meta.addView(Ui.kv(this, "Area", Ui.fmt(f.d("area")) + " ha"));
        meta.addView(Ui.kv(this, "Variety", f.s("variety")));
        meta.addView(Ui.kv(this, "Planting", planted ? Dates.nice(f.s("planting_date")) : "-"));
        meta.addView(Ui.kv(this, "Expected harvest", planted ? Dates.nice(Dates.parse(f.s("planting_date")).plusDays(st.total).toString()) : "-"));
        hr.addView(meta, Ui.weight(1.4f));
        head.addView(hr);
        if (planted) {
            LinearLayout bar = Ui.vbox(this);
            bar.setBackground(Ui.round(Ui.pal.primaryLight, Ui.dp(this, 10)));
            Ui.pad(bar, 10);
            bar.addView(Ui.text(this, "Growth stage: " + st.names[idx] + " (estimated)", 15, Ui.pal.primaryDark, true));
            android.widget.ProgressBar pb = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(st.total);
            pb.setProgress((int) Math.min(st.total, dap));
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.pal.primary));
            bar.addView(pb);
            bar.addView(Ui.muted(this, "Day " + dap + " / " + st.total + " (" + Math.min(100, Math.round(100.0 * dap / st.total)) + "%)"));
            head.addView(Ui.space(this, 1, 8));
            head.addView(bar);
        }
        c.addView(head);

        Row h = db.row("SELECT value, unit FROM measurements WHERE field_id=? AND type='Plant height' ORDER BY id DESC LIMIT 1", f.s("id"));
        Row lc = db.row("SELECT value FROM measurements WHERE field_id=? AND type='Leaf count' ORDER BY id DESC LIMIT 1", f.s("id"));
        Row dg = db.row("SELECT value FROM measurements WHERE field_id=? AND type='DGCI' ORDER BY id DESC LIMIT 1", f.s("id"));
        List<View> s = list();
        s.add(Ui.stat(this, "📅", planted ? dap + " days" : "-", "Days After Planting", Ui.pal.primary));
        s.add(Ui.stat(this, "🌱", planted ? st.names[idx] : f.s("stage"), "Growth Stage", Ui.pal.primary));
        s.add(Ui.stat(this, "📏", h == null ? "not measured" : Ui.fmt(h.d("value")) + " " + h.s("unit"), "Plant Height", Ui.TEAL));
        s.add(Ui.stat(this, "🍃", lc == null ? "not measured" : Ui.fmt(lc.d("value")) + " leaves", "Leaf Count", Ui.TEAL));
        s.add(Ui.stat(this, "🛡️", dg == null ? "no data" : "DGCI " + Ui.fmt2(dg.d("value")), "Crop Colour", Ui.BLUE));
        c.addView(Ui.grid(this, s, Ui.cols(this, 5, 2)));

        LinearLayout two = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        two.setGravity(Gravity.TOP);
        LinearLayout a = Ui.vbox(this), b = Ui.vbox(this);
        two.addView(a, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        two.addView(b, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        c.addView(two);
        entries(a, f, true);

        if (planted) {
            LinearLayout tl = Ui.section(b, "📈", "Growth Timeline (estimated)", null, null);
            String[] subs = new String[st.names.length];
            LocalDate p = Dates.parse(f.s("planting_date"));
            for (int i = 0; i < subs.length; i++) subs[i] = p.plusDays(st.startDap[i]).format(Dates.SHORT);
            tl.addView(new TimelineView(this, st.names, subs, idx));
        }
        LinearLayout ph = Ui.section(b, "📸", "Field Photos", "Add", v -> open(MeasurementActivity.class, MeasurementActivity.TAB_IMAGE));
        List<Row> photos = db.rows("SELECT * FROM measurements WHERE field_id=? AND source LIKE '%|%' GROUP BY created ORDER BY id DESC LIMIT 3", f.s("id"));
        if (photos.isEmpty()) ph.addView(Ui.muted(this, "No photos yet. Image measurements saved for this field appear here."));
        List<View> ref = list();
        int[] pics = {R.drawable.img_photo_planting, R.drawable.img_photo_early, R.drawable.img_photo_tiller, R.drawable.img_rice_panicle};
        String[] caps = {"Planting", "Early growth", "Tillering", "Heading"};
        for (int i = 0; i < pics.length; i++) ref.add(Img.card(this, pics[i], caps[i], "reference photo", 120, null));
        ph.addView(Ui.strip(this, ref));
        for (Row r : photos) ph.addView(Ui.listRow(this, "🖼️", r.s("created"), r.s("type") + " " + Ui.fmt2(r.d("value")) + " " + r.s("unit"), null, null));

        // activity summary donut
        List<Row> types = db.rows("SELECT type, COUNT(*) n FROM activities WHERE field_id=? GROUP BY type ORDER BY n DESC", f.s("id"));
        LinearLayout sum = Ui.section(a, "📋", "Field Activity Summary (this season)", null, null);
        int total = 0;
        double[] vals = new double[types.size()];
        int[] cols = {Ui.pal.primary, Ui.BLUE, Ui.ORANGE, Ui.PURPLE, Ui.GREY, Ui.TEAL, Ui.RED};
        for (int i = 0; i < types.size(); i++) {
            vals[i] = types.get(i).d("n");
            total += (int) vals[i];
        }
        LinearLayout row = Ui.hbox(this);
        row.addView(new DonutView(this, vals, cols, String.valueOf(total), "Activities"));
        LinearLayout leg = Ui.vbox(this);
        leg.setPadding(Ui.dp(this, 12), 0, 0, 0);
        for (int i = 0; i < types.size(); i++) {
            TextView t = Ui.text(this, "● " + types.get(i).s("type") + "   " + types.get(i).s("n") + " (" + Math.round(100 * vals[i] / Math.max(1, total)) + "%)",
                    13, cols[i % cols.length], true);
            leg.addView(t);
        }
        row.addView(leg, Ui.weight(1));
        sum.addView(row);

        if (planted) {
            LinearLayout pr = Ui.section(b, "📈", "Crop Progress & Forecast", null, null);
            int n = 10;
            String[] x = new String[n + 1];
            double[] actual = new double[n + 1], expected = new double[n + 1];
            LocalDate p = Dates.parse(f.s("planting_date"));
            int marker = -1;
            for (int i = 0; i <= n; i++) {
                int day = st.total * i / n;
                x[i] = p.plusDays(day).format(Dates.SHORT);
                expected[i] = 100.0 * day / st.total;
                actual[i] = day <= dap ? expected[i] : Double.NaN;
                if (day <= dap) marker = i;
            }
            pr.addView(new LineChartView(this, x, 0, 100, 0, 0)
                    .add(new LineChartView.Series("Progress to date", actual, Ui.pal.primary, false, false))
                    .add(new LineChartView.Series("Expected", expected, Ui.BLUE, false, true))
                    .marker(marker, "Now: " + Math.min(100, Math.round(100.0 * dap / st.total)) + "% (" + st.names[idx] + ")"));
            pr.addView(Ui.muted(this, "Progress follows the calendar model (" + Agro.STAGE_MODEL + "). Record growth measurements to compare with observations."));
        }
    }

    private void entries(LinearLayout c, Row f, boolean recent) {
        LinearLayout card = Ui.section(c, "📝", recent ? "Recent Diary Entries" : "Diary entries · " + f.s("id"),
                recent ? "View All" : "Add entry", v -> {
                    if (recent) selectTab(1);
                    else MyFarmActivity.activityDialog(this, null, fieldId, this::refresh);
                });
        List<Row> rows = db.rows("SELECT * FROM activities WHERE field_id=? ORDER BY date DESC" + (recent ? " LIMIT 5" : ""), f.s("id"));
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No diary entries for this field."));
        for (Row r : rows) {
            String icon = r.s("type").equals("Irrigation") ? "💧" : r.s("type").equals("Fertilization") ? "🧪"
                    : r.s("type").equals("Weeding") ? "🌿" : r.s("type").startsWith("Pest") ? "🐞" : r.s("type").equals("Planting") ? "🌱" : "📝";
            card.addView(Ui.listRow(this, icon, Dates.nice(r.s("date")) + (r.b("done") ? "" : " (planned)"), r.s("type") + ": " + r.s("description"), null,
                    v -> MyFarmActivity.activityDialog(this, r, fieldId, this::refresh)));
        }
        if (!recent) card.addView(Ui.button(this, "➕ Add diary entry", Ui.pal.primary, v -> MyFarmActivity.activityDialog(this, null, fieldId, this::refresh)));
    }

    private void growth(LinearLayout c, Row f) {
        LinearLayout card = Ui.section(c, "📏", "Growth records · " + f.s("id"), "Measure", v -> open(MeasurementActivity.class));
        List<Row> rows = db.rows("SELECT * FROM measurements WHERE field_id=? ORDER BY id DESC", f.s("id"));
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No growth records for this field. Use Measurement › Take Measurement."));
        for (Row r : rows)
            card.addView(Ui.listRow(this, r.b("experimental") ? "⚗️" : "📏", r.s("type") + ": " + Ui.fmt2(r.d("value")) + " " + r.s("unit"),
                    r.s("created") + " · " + r.s("method"), null, null));
    }
}
