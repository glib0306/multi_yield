package org.hyf.farming.screens;

import android.graphics.Color;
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
import org.hyf.farming.ui.widget.RiskBarView;
import org.hyf.farming.ui.widget.TimelineView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * FOR-01..FOR-03: imported forecasts (with provenance and issue date) are kept apart from local estimates
 * (with model version, input completeness and uncertainty). Stale data is never shown as live weather.
 */
public class ForecastActivity extends BaseActivity {
    private String region = "All";
    private boolean sortNewest = true;

    @Override protected String screenTitle() { return "Forecast"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_forecast; }
    @Override protected String screenSubtitle() { return "Weather, Crop Growth and Pest Prediction"; }
    @Override protected String screenIcon() { return "⛅"; }
    @Override protected String navKey() { return "forecast"; }
    @Override protected String[] tabs() { return new String[]{"⛅ Weather Forecast", "🌱 Crop Growth Forecast", "🐛 Pest Forecast", "📰 Bulletins"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        licenseBanner(c, "forecast", "Forecast");
        switch (tab) {
            case 1: growth(c); break;
            case 2: pests(c); break;
            case 3: bulletins(c); break;
            default: weather(c);
        }
    }

    // ------------------------------------------------------------------ weather

    private void weather(LinearLayout c) {
        LinearLayout pair = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        pair.setGravity(Gravity.TOP);
        LinearLayout a = Ui.vbox(this), b = Ui.vbox(this);
        pair.addView(a, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        pair.addView(b, Ui.wide(this) ? Ui.weight(1.3f) : Ui.fill());
        c.addView(pair);

        Row now = Agro.latest(db, "S-01");
        LinearLayout cur = Ui.section(a, "📍", "Current Conditions · Field-01", null, null);
        if (now == null) cur.addView(Ui.muted(this, "No local sensor readings. Import sensor data to see current conditions."));
        else {
            LinearLayout box = Ui.hbox(this);
            box.setBackground(Ui.gradient(Ui.dp(this, 12), 0xFF3F8FE0, 0xFF8EC5FF));
            Ui.pad(box, 14);
            box.addView(Ui.icon(this, "⛅", 48));
            box.addView(Ui.space(this, 10, 1));
            LinearLayout t = Ui.vbox(this);
            t.addView(Ui.text(this, Ui.fmt(now.d("temperature")) + "°C", 36, Color.WHITE, true));
            t.addView(Ui.text(this, "RH " + Ui.fmt(now.d("humidity")) + "%  ·  Wind " + Ui.fmt(now.d("wind")) + " m/s", 13, Color.WHITE, false));
            box.addView(t, Ui.weight(1));
            cur.addView(box);
            long ageMin = minutesSince(now.s("ts"));
            cur.addView(Ui.muted(this, "Source: local sensor S-01 reading at " + now.s("ts")
                    + (ageMin > 180 ? "  ⚠ not live: last reading " + (ageMin / 60) + " h ago" : "")));
        }

        List<Row> days = db.rows("SELECT * FROM forecasts WHERE day>=? ORDER BY day LIMIT 7", Dates.today());
        LinearLayout fc = Ui.section(b, "📅", "7-Day Weather Forecast", null, null);
        if (days.isEmpty()) {
            fc.addView(Ui.banner(this, "No current forecast. The last imported bulletin has expired. Import a new .hyfdata forecast package from your institute.", Ui.ORANGE));
        } else {
            Row first = days.get(0);
            long age = Dates.daysSince(first.s("issued"));
            fc.addView(Ui.chip(this, "IMPORTED · " + first.s("source") + " · issued " + Dates.nice(first.s("issued")), Ui.light(Ui.BLUE), Ui.BLUE));
            if (age > 2) fc.addView(Ui.banner(this, "⚠ This forecast was issued " + age + " days ago and may be out of date.", Ui.ORANGE));
            List<View> cells = list();
            for (Row d : days) {
                LinearLayout cell = Ui.vbox(this);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setBackground(Ui.round(0xFFF3F8FF, Ui.dp(this, 10)));
                Ui.pad(cell, 6);
                java.time.LocalDate ld = Dates.parse(d.s("day"));
                String dow = ld == null ? d.s("day") : ld.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.US);
                cell.addView(Ui.text(this, dow, 13, Ui.pal.text, true));
                cell.addView(Ui.icon(this, d.s("icon"), 24));
                cell.addView(Ui.text(this, Ui.fmt(d.d("hi")) + "°", 15, Ui.RED, true));
                cell.addView(Ui.text(this, Ui.fmt(d.d("lo")) + "°", 14, Ui.BLUE, true));
                cell.addView(Ui.muted(this, Ui.fmt(d.d("rain")) + " mm"));
                cells.add(cell);
            }
            fc.addView(Ui.grid(this, cells, 7));
        }

        // Results & recommendations
        LinearLayout rec = Ui.section(c, "📋", "Forecast Results & Recommendations", null, null);
        String w;
        if (days.size() >= 3) {
            double rain = 0;
            for (int i = 0; i < 3; i++) rain += days.get(i).d("rain");
            w = rain < 5 ? "Next 3 days: mostly dry (" + Ui.fmt(rain) + " mm), suitable for field operations."
                    : "Next 3 days: " + Ui.fmt(rain) + " mm rain expected; plan spraying and fertilizing around rain.";
        } else w = "No current imported forecast.";
        Row rice = db.row("SELECT * FROM fields WHERE crop='Rice' ORDER BY id LIMIT 1");
        String g = "No rice field registered.";
        if (rice != null) {
            Agro.Stages st = Agro.stages("Rice");
            long dap = Dates.daysSince(rice.s("planting_date"));
            int idx = st.index(dap);
            g = rice.s("name") + ": estimated " + st.names[idx] + " (day " + dap + "). "
                    + (idx == 1 ? "Continue tillering management and nitrogen top dressing." : "Follow stage-specific practices.");
        }
        Agro.Risk[] risks = Agro.riceRisks(db, "S-01");
        Agro.Risk top = risks[0];
        for (Agro.Risk r : risks) if (r.score > top.score) top = r;
        String p = top.level.equals("Low") ? "All modelled pest risks are low; keep routine scouting."
                : top.level + " risk of " + top.pest.toLowerCase(Locale.US) + ": strengthen field monitoring before any control.";
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"⛅ Weather", w, "Imported"});
        rows.add(new String[]{"🌱 Crop Growth", g, "Local estimate"});
        rows.add(new String[]{"🐛 Pest & Disease", p, "Local estimate"});
        if (rice != null) {
            Agro.Irrigation ir = irrigationFor(rice);
            rows.add(new String[]{"💧 Irrigation", rice.s("name") + ": " + ir.advice + " (need " + Math.round(ir.need3mm) + " mm / 3 days, ±"
                    + Math.round(ir.uncertaintyPct) + "%)", "Local estimate"});
        }
        Row y = db.row("SELECT * FROM yields ORDER BY year DESC LIMIT 1");
        rows.add(new String[]{"📊 Yield", y == null ? "No yield history."
                : "Last recorded farm yield " + Ui.fmt(y.d("tonnes")) + " t (" + y.s("year") + "). Per-field yield model not installed.", "Records"});
        rec.addView(Ui.table(this, new String[]{"Topic", "Result", "Type"}, rows, new float[]{1.1f, 3f, 1f}, null));
    }

    private Agro.Irrigation irrigationFor(Row f) {
        org.hyf.farming.core.Geo.Frame fr = org.hyf.farming.core.Geo.frame(this);
        double lat = fr == null ? 25 : (fr.north + fr.south) / 2;
        return Agro.irrigation(db, f, "S-01", lat, fr == null);
    }

    /** FOR-02 irrigation need with inputs, model version and uncertainty. */
    private View irrigationBox(Row f) {
        Agro.Irrigation ir = irrigationFor(f);
        LinearLayout box = Ui.vbox(this);
        int col = "High".equals(ir.level) ? Ui.RED : "Moderate".equals(ir.level) ? Ui.ORANGE : Ui.BLUE;
        box.setBackground(Ui.roundStroke(Ui.light(col), Ui.dp(this, 12), Ui.mix(col, 0xFFFFFFFF, 0.6f), 1));
        Ui.pad(box, 10);
        LinearLayout head = Ui.hbox(this);
        head.addView(Ui.text(this, "💧 Irrigation need (next 3 days)", 14, Ui.pal.text, true), Ui.weight(1));
        head.addView(Ui.chip(this, ir.level, col, 0xFFFFFFFF));
        box.addView(head);
        box.addView(Ui.body(this, ir.advice));
        box.addView(Ui.kv(this, "Reference ET0", String.format(Locale.US, "%.1f mm/day", ir.et0)));
        box.addView(Ui.kv(this, "Crop coefficient Kc", String.format(Locale.US, "%.2f (%s)", ir.kc, ir.stage)));
        box.addView(Ui.kv(this, "Crop use / forecast rain", String.format(Locale.US, "%.0f mm / %.0f mm", ir.etc3, ir.rain3)));
        box.addView(Ui.kv(this, "Soil moisture", ir.soilData ? Ui.fmt(ir.soilMoisture) + " %" : "no sensor data"));
        box.addView(Ui.kv(this, "Estimated need", String.format(Locale.US, "%.0f mm ± %.0f%%", ir.need3mm, ir.uncertaintyPct)));
        box.addView(Ui.muted(this, "Inputs " + Math.round(ir.completeness * 100) + "% complete: temperature " + ir.tempDays + "/7 days, rain "
                + (ir.rainDays > 0 ? "measured" : "from forecast only") + ", soil moisture " + (ir.soilData ? "✓" : "✗")
                + ", latitude " + (ir.latitudeAssumed ? "assumed 25° (georeference the farm in GIS Map)" : "from farm map") + ". Model: " + Agro.IRRIGATION_MODEL + "."));
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.setMargins(0, Ui.dp(this, 8), 0, 0);
        box.setLayoutParams(lp);
        return box;
    }

    private static long minutesSince(String ts) {
        try {
            java.time.LocalDateTime t = java.time.LocalDateTime.parse(ts, Dates.TS);
            return java.time.Duration.between(t, java.time.LocalDateTime.now()).toMinutes();
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    // ------------------------------------------------------------------ crop growth

    private void growth(LinearLayout c) {
        c.addView(Ui.banner(this, "LOCAL ESTIMATE · " + Agro.STAGE_MODEL + ". Stage dates are estimates (± 7 days) and are not observations.", Ui.BLUE));
        int days = (int) db.num("SELECT COUNT(DISTINCT substr(ts,1,10)) FROM readings WHERE sensor_id='S-01'");
        for (Row f : db.rows("SELECT * FROM fields WHERE planting_date IS NOT NULL ORDER BY id")) {
            Agro.Stages st = Agro.stages(f.s("crop"));
            long dap = Dates.daysSince(f.s("planting_date"));
            int idx = st.index(dap);
            LinearLayout card = Ui.section(c, "🌾", f.s("crop") + " · " + f.s("name") + " (" + Ui.fmt(f.d("area")) + " ha)", null, null);
            card.addView(Img.photo(this, f.s("crop").equalsIgnoreCase("Rice") ? R.drawable.img_rice_panicle : Img.crop(f.s("crop")), 110, 12));
            card.addView(Ui.space(this, 1, 6));
            card.addView(Ui.kv(this, "Variety", f.s("variety")));
            card.addView(Ui.kv(this, "Planted", Dates.nice(f.s("planting_date")) + "  (day " + dap + " of ~" + st.total + ")"));
            card.addView(Ui.kv(this, "Estimated stage", st.names[idx]));
            if (idx + 1 < st.names.length)
                card.addView(Ui.kv(this, "Next stage", st.names[idx + 1] + " in ~" + Math.max(0, st.startDap[idx + 1] - dap) + " days"));
            else
                card.addView(Ui.kv(this, "Estimated harvest", "in ~" + Math.max(0, st.total - dap) + " days"));
            String[] subs = new String[st.names.length];
            for (int i = 0; i < subs.length; i++)
                subs[i] = i < idx ? "(done)" : i == idx ? "(now)" : "(" + (st.startDap[i] - dap) + " d)";
            card.addView(new TimelineView(this, st.names, subs, idx));
            card.addView(irrigationBox(f));
            card.addView(Ui.muted(this, "Input completeness: planting date ✓, variety " + (f.s("variety").isEmpty() ? "✗" : "✓")
                    + ", temperature history " + days + "/30 days (" + Math.round(Agro.completeness(days, 30) * 100) + "%). Uncertainty ± 7 days."));
        }
    }

    // ------------------------------------------------------------------ pests

    private void pests(LinearLayout c) {
        c.addView(Ui.banner(this, "LOCAL ESTIMATE · " + Agro.RISK_MODEL + ". Risk indicates favourable weather only; confirm by field scouting.", Ui.BLUE));
        Agro.Risk[] risks = Agro.riceRisks(db, "S-01");
        LinearLayout card = Ui.section(c, "🐞", "Pest & Disease Risk · Rice (Field-01)", null, null);
        for (Agro.Risk r : risks) {
            LinearLayout head = Ui.hbox(this);
            head.addView(Img.thumb(this, Img.pest(r.pest), 48));
            head.addView(Ui.space(this, 10, 1));
            head.addView(Ui.text(this, r.pest, 15, Ui.pal.text, true), Ui.weight(1));
            int col = r.level.equals("High") ? Ui.RED : r.level.equals("Moderate") ? Ui.ORANGE : Ui.pal.primary;
            head.addView(Ui.chip(this, "Risk: " + r.level, col, Color.WHITE));
            card.addView(head);
            card.addView(new RiskBarView(this, r.score));
            card.addView(Ui.muted(this, r.basis));
            TextView adv = Ui.body(this, advice(r));
            adv.setPadding(0, Ui.dp(this, 2), 0, 0);
            card.addView(adv);
            TextView more = Ui.text(this, "Read guidance ›", 13, Ui.BLUE, false);
            more.setOnClickListener(v -> {
                Row a = db.row("SELECT id FROM articles WHERE title LIKE ? LIMIT 1", "%" + r.pest.replace("Rice ", "") + "%");
                if (a != null) ArticleActivity.open(this, a.l("id"));
            });
            card.addView(more);
            card.addView(Ui.divider(this));
        }
        card.addView(Ui.muted(this, "Model: " + Agro.RISK_MODEL + ". Inputs: hourly temperature and humidity from the last 7 days."));
    }

    private static String advice(Agro.Risk r) {
        switch (r.level) {
            case "High": return "Scout at least twice this week. Act only if counts or lesions exceed local thresholds.";
            case "Moderate": return "Scout weekly and keep fertilization balanced.";
            default: return "Routine monitoring.";
        }
    }

    // ------------------------------------------------------------------ bulletins (region / year / sort)

    private void bulletins(LinearLayout c) {
        List<View> chips = list();
        List<String> regions = new ArrayList<>();
        regions.add("All");
        for (Row r : db.rows("SELECT DISTINCT region FROM bulletins ORDER BY region")) regions.add(r.s("region"));
        for (String r : regions) chips.add(Ui.toggle(this, r, r.equals(region), v -> {
            region = r;
            refresh();
        }));
        chips.add(Ui.toggle(this, sortNewest ? "Sort: Newest" : "Sort: Browsing order", true, v -> {
            sortNewest = !sortNewest;
            refresh();
        }));
        c.addView(Ui.strip(this, chips));
        String order = sortNewest ? "issued DESC" : "opened DESC, issued DESC";
        List<Row> rows = region.equals("All") ? db.rows("SELECT * FROM bulletins ORDER BY year DESC, " + order)
                : db.rows("SELECT * FROM bulletins WHERE region=? ORDER BY year DESC, " + order, region);
        String year = null;
        LinearLayout card = null;
        for (Row r : rows) {
            if (!r.s("year").equals(year)) {
                year = r.s("year");
                card = Ui.section(c, "📰", "Bulletins " + year, null, null);
            }
            card.addView(Ui.listRow(this, "📄", r.s("title"), r.s("region") + " · " + r.s("source") + " · issued " + Dates.nice(r.s("issued")),
                    null, v -> {
                        db.exec("UPDATE bulletins SET opened=opened+1 WHERE id=?", r.s("id"));
                        Ui.info(this, r.s("title"), r.s("body") + "\n\nSource: " + r.s("source") + "\nRegion: " + r.s("region") + "\nIssued: " + r.s("issued"));
                    }));
        }
        if (rows.isEmpty()) c.addView(Ui.banner(this, "No bulletins for this region.", Ui.GREY));
    }
}
