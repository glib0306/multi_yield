package org.hyf.farming.screens;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Agro;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.R;
import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;
import org.hyf.farming.ui.widget.BarChartView;
import org.hyf.farming.ui.widget.DonutView;
import org.hyf.farming.ui.widget.FieldMapView;

import java.util.ArrayList;
import java.util.List;

/** My Farm: fields, crops, activities, season progress and yield history. */
public class MyFarmActivity extends BaseActivity {
    public static final String[] ACTIVITY_TYPES = {"Fertilization", "Irrigation", "Pest & Disease Control", "Weeding", "Planting", "Harvest", "Other"};

    @Override protected String screenTitle() { return "My Farm"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_farm; }
    @Override protected String screenSubtitle() { return "Manage My Farms, Fields, Crops and Daily Activities"; }
    @Override protected String screenIcon() { return "🏡"; }
    @Override protected String navKey() { return "farm"; }
    @Override protected String[] tabs() { return new String[]{"🏠 Overview", "🌾 Fields", "✅ Activities", "📊 Yield & Reports"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case 1: fields(c); break;
            case 2: activities(c, false); break;
            case 3: yields(c); break;
            default: overview(c);
        }
    }

    private void overview(LinearLayout c) {
        String farm = Prefs.str(this, "farm_name", "Green Valley Farm");
        String district = Prefs.str(this, "farm_district", "North District");
        double area = db.num("SELECT SUM(area) FROM fields");
        LinearLayout pair = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        pair.setGravity(Gravity.TOP);
        LinearLayout banner = Ui.vbox(this);
        banner.setBackground(Img.coverH(this, R.drawable.img_farm_banner, 16, 0xE61B5E20, 0x991B5E20, 0x10000000));
        banner.setClipToOutline(true);
        banner.setElevation(Ui.dp(this, 2));
        banner.setMinimumHeight(Ui.dp(this, 170));
        banner.setGravity(Gravity.BOTTOM);
        Ui.pad(banner, 18);
        banner.addView(Ui.text(this, farm, 24, 0xFFFFFFFF, true));
        banner.addView(Ui.text(this, "📍 " + district + "  |  " + Ui.fmt(area) + " ha", 14, 0xEEFFFFFF, false));
        TextView edit = Ui.chip(this, "✏️ Edit", 0x33FFFFFF, 0xFFFFFFFF);
        edit.setOnClickListener(v -> editFarm(farm, district));
        banner.addView(Ui.space(this, 1, 6));
        banner.addView(edit, new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout sum = Ui.card(this);
        sum.addView(Ui.title(this, "🌱 Farm Summary"));
        List<View> s = list();
        s.add(Ui.stat(this, "🌾", Ui.fmt(area) + " ha", "Total Area", Ui.pal.primary));
        s.add(Ui.stat(this, "🟩", Ui.fmt(db.num("SELECT COUNT(*) FROM fields")), "Fields", Ui.pal.primary));
        s.add(Ui.stat(this, "🌱", Ui.fmt(db.num("SELECT COUNT(DISTINCT crop) FROM fields WHERE crop!='Fallow'")), "Crops", Ui.pal.primary));
        Row y = db.row("SELECT * FROM yields ORDER BY year DESC LIMIT 1");
        s.add(Ui.stat(this, "💰", y == null ? "-" : Ui.fmt(y.d("tonnes")) + " t", "Last Season Yield", Ui.GOLD));
        sum.addView(Ui.grid(this, s, 2));
        if (Ui.wide(this)) {
            int m = Ui.dp(this, 6);
            LinearLayout.LayoutParams l1 = Ui.weight(1), l2 = Ui.weight(1);
            l1.setMargins(m, m, m, m);
            l2.setMargins(m, m, m, m);
            pair.addView(banner, l1);
            pair.addView(sum, l2);
        } else {
            pair.addView(Ui.margins(banner, 6, 6, 6, 6));
            pair.addView(sum);
        }
        c.addView(pair);

        LinearLayout two = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        two.setGravity(Gravity.TOP);
        LinearLayout a = Ui.vbox(this), b = Ui.vbox(this);
        two.addView(a, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        two.addView(b, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        c.addView(two);

        LinearLayout ft = Ui.section(a, "📋", "Fields (" + Ui.fmt(db.num("SELECT COUNT(*) FROM fields")) + ")", "View Map", v -> open(GisMapActivity.class));
        ft.addView(fieldTable());
        LinearLayout map = Ui.section(b, "🗺️", "Farm Map", "View Full Map", v -> open(GisMapActivity.class));
        FieldMapView mv = new FieldMapView(this, 220);
        for (Row f : db.rows("SELECT * FROM fields"))
            mv.addShape(new FieldMapView.Shape(f.s("id"), f.s("id"), Ui.fmt(f.d("area")) + " ha", FieldMapView.parse(f.s("polygon")), GisMapActivity.cropColor(f.s("crop"))));
        mv.setOnShape(id -> startActivity(new Intent(this, CropDiaryActivity.class).putExtra("field", id)));
        map.addView(mv);

        // season progress
        LinearLayout prog = Ui.section(a, "🌱", "This Season Progress", null, null);
        double done = db.num("SELECT COUNT(*) FROM activities WHERE done=1"), all = db.num("SELECT COUNT(*) FROM activities");
        double mgmt = all == 0 ? 0 : 100 * done / all;
        double harvest = db.num("SELECT COUNT(*) FROM activities WHERE type='Harvest' AND done=1") > 0 ? 100 : 0;
        double overall = (100 + 100 + mgmt + harvest) / 4;
        LinearLayout pr = Ui.hbox(this);
        pr.addView(new DonutView(this, new double[]{overall, 100 - overall}, new int[]{Ui.pal.primary, 0xFFE0E0E0}, Math.round(overall) + "%", "Overall"));
        LinearLayout leg = Ui.vbox(this);
        leg.setPadding(Ui.dp(this, 14), 0, 0, 0);
        leg.addView(Ui.kv(this, "🟢 Land Preparation", "100%"));
        leg.addView(Ui.kv(this, "🟢 Planting", "100%"));
        leg.addView(Ui.kv(this, "🟡 Crop Management", Math.round(mgmt) + "%"));
        leg.addView(Ui.kv(this, "⚪ Harvest", Math.round(harvest) + "%"));
        pr.addView(leg, Ui.weight(1));
        prog.addView(pr);

        activities(b, true);

        LinearLayout yl = Ui.section(a, "📈", "Yield Trend (t)", null, null);
        yl.addView(yieldChart());

        LinearLayout qa = Ui.section(b, "⚡", "Quick Actions", null, null);
        qa.addView(Ui.buttonRow(this, Ui.button(this, "➕ Add Field", Ui.pal.primary, v -> fieldDialog(null)),
                Ui.button(this, "📝 Record Activity", Ui.BLUE, v -> activityDialog(null))));
        qa.addView(Ui.buttonRow(this, Ui.button(this, "🌱 Add Crop", Ui.ORANGE, v -> addCrop()),
                Ui.button(this, "📊 View Report", Ui.PURPLE, v -> report())));
    }

    private View fieldTable() {
        List<Row> fields = db.rows("SELECT * FROM fields ORDER BY id");
        List<String[]> rows = new ArrayList<>();
        for (Row f : fields) {
            String stage = f.s("stage");
            if (!f.s("planting_date").isEmpty()) {
                Agro.Stages st = Agro.stages(f.s("crop"));
                stage = st.names[st.index(Dates.daysSince(f.s("planting_date")))];
            }
            String status = f.s("status").equals("ok") ? "✅" : f.s("status").equals("warn") ? "🟠" : "⏸️";
            rows.add(new String[]{f.s("id"), Ui.fmt(f.d("area")), f.s("crop"), stage, status});
        }
        return Ui.table(this, new String[]{"Field", "Area (ha)", "Crop", "Stage", "Status"}, rows, new float[]{0.8f, 0.9f, 1.1f, 1.2f, 0.7f},
                i -> fieldDialog(fields.get(i)));
    }

    private View yieldChart() {
        List<Row> ys = db.rows("SELECT * FROM yields ORDER BY year");
        String[] l = new String[ys.size()];
        double[] v = new double[ys.size()];
        for (int i = 0; i < ys.size(); i++) {
            l[i] = ys.get(i).s("year");
            v[i] = ys.get(i).d("tonnes");
        }
        return new BarChartView(this, l, v, Ui.pal.primary);
    }

    private void fields(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🌾", "Fields & Plots", "Add Field", v -> fieldDialog(null));
        card.addView(fieldTable());
        card.addView(Ui.muted(this, "Tap a row to edit. Stage is estimated from the planting date."));
    }

    private void activities(LinearLayout c, boolean recentOnly) {
        LinearLayout card = Ui.section(c, "📅", recentOnly ? "Activities (Recent)" : "All activities", recentOnly ? "View All" : "Record",
                v -> {
                    if (recentOnly) selectTab(2);
                    else activityDialog(null);
                });
        List<Row> rows = recentOnly
                ? db.rows("SELECT * FROM (SELECT * FROM activities WHERE date>=? ORDER BY date LIMIT 2) UNION SELECT * FROM (SELECT * FROM activities WHERE date<? ORDER BY date DESC LIMIT 4) ORDER BY date DESC",
                Dates.today(), Dates.today())
                : db.rows("SELECT * FROM activities ORDER BY date DESC");
        for (Row r : rows) {
            String icon = r.b("done") ? "✅" : Dates.daysSince(r.s("date")) > 0 ? "⚠️" : "🕒";
            LinearLayout row = Ui.listRow(this, icon, Dates.shortDate(r.s("date")) + "  " + r.s("type") + " (" + r.s("field_id") + ")", r.s("description"), null, v -> activityDialog(r));
            card.addView(row);
        }
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No activities recorded."));
    }

    private void yields(LinearLayout c) {
        LinearLayout card = Ui.section(c, "📈", "Yield Trend (t)", "Add year", v -> {
            LinearLayout f = Ui.form(this);
            EditText yr = Ui.number(this, "Year", String.valueOf(java.time.LocalDate.now().getYear()));
            EditText t = Ui.number(this, "Total harvest (t)", null);
            f.addView(yr);
            f.addView(t);
            Ui.dialog(this, "Record season yield").setView(f).setPositiveButton("Save", (d, w) -> {
                try {
                    db.exec("INSERT OR REPLACE INTO yields(year, tonnes) VALUES(?,?)", Integer.parseInt(yr.getText().toString()), Double.parseDouble(t.getText().toString()));
                    refresh();
                } catch (NumberFormatException e) {
                    Ui.toast(this, "Enter a year and a number.");
                }
            }).setNegativeButton("Cancel", null).show();
        });
        card.addView(yieldChart());
        report(c);
    }

    private void report(LinearLayout c) {
        LinearLayout r = Ui.section(c, "📊", "Season report", "Export", v -> open(DataExchangeActivity.class, DataExchangeActivity.TAB_EXPORT));
        r.addView(Ui.body(this, reportText()));
    }

    private String reportText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Season ").append(Dates.season(java.time.LocalDate.now())).append("\n");
        sb.append("Fields: ").append(Ui.fmt(db.num("SELECT COUNT(*) FROM fields"))).append(", total ").append(Ui.fmt(db.num("SELECT SUM(area) FROM fields"))).append(" ha\n");
        for (Row t : db.rows("SELECT type, COUNT(*) n, SUM(done) d FROM activities GROUP BY type ORDER BY n DESC"))
            sb.append("• ").append(t.s("type")).append(": ").append(t.s("d")).append(" done / ").append(t.s("n")).append(" planned\n");
        sb.append("Measurements recorded: ").append(Ui.fmt(db.num("SELECT COUNT(*) FROM measurements"))).append("\n");
        sb.append("Open purchase requests: ").append(Ui.fmt(db.num("SELECT COUNT(*) FROM requests WHERE status LIKE 'Pending%'")));
        return sb.toString();
    }

    private void report() {
        Ui.dialog(this, "Farm report").setMessage(reportText()).setPositiveButton("Close", null)
                .setNeutralButton("Copy", (d, w) -> Ui.copy(this, "report", reportText())).show();
    }

    private void editFarm(String farm, String district) {
        LinearLayout f = Ui.form(this);
        EditText n = Ui.input(this, "Farm name", farm);
        EditText d = Ui.input(this, "District", district);
        f.addView(n);
        f.addView(d);
        Ui.dialog(this, "Farm profile").setView(f).setPositiveButton("Save", (x, w) -> {
            Prefs.setStr(this, "farm_name", n.getText().toString().trim());
            Prefs.setStr(this, "farm_district", d.getText().toString().trim());
            refresh();
        }).setNegativeButton("Cancel", null).show();
    }

    private void fieldDialog(Row f) {
        LinearLayout form = Ui.form(this);
        int n = (int) db.num("SELECT COUNT(*) FROM fields") + 1;
        EditText id = Ui.input(this, "Field ID", f == null ? String.format(java.util.Locale.US, "F-%02d", n) : f.s("id"));
        id.setEnabled(f == null);
        EditText area = Ui.number(this, "Area (ha)", f == null ? null : Ui.fmt(f.d("area")));
        EditText crop = Ui.input(this, "Crop (Rice, Maize, Soybean, Wheat, Vegetable, Fallow)", f == null ? null : f.s("crop"));
        EditText variety = Ui.input(this, "Variety", f == null ? null : f.s("variety"));
        EditText plant = Ui.input(this, "Planting date (yyyy-mm-dd)", f == null ? Dates.today() : f.s("planting_date"));
        for (View v : new View[]{id, area, crop, variety, plant}) form.addView(v);
        android.app.AlertDialog.Builder b = Ui.dialog(this, f == null ? "Add field" : "Edit " + f.s("id")).setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    double a;
                    try {
                        a = Double.parseDouble(area.getText().toString());
                    } catch (NumberFormatException e) {
                        a = -1;
                    }
                    String pd = plant.getText().toString().trim();
                    if (a <= 0 || id.getText().toString().trim().isEmpty() || (!pd.isEmpty() && Dates.parse(pd) == null)) {
                        Ui.toast(this, "Check the ID, area (> 0) and date format.");
                        return;
                    }
                    String cr = crop.getText().toString().trim();
                    boolean fallow = cr.equalsIgnoreCase("fallow");
                    if (f == null) {
                        if (db.scalar("SELECT 1 FROM fields WHERE id=?", id.getText().toString().trim()) != null) {
                            Ui.toast(this, "That field ID already exists.");
                            return;
                        }
                        db.exec("INSERT INTO fields(id, name, area, crop, variety, stage, status, planting_date, polygon, updated) VALUES(?,?,?,?,?,?,?,?,?,?)",
                                id.getText().toString().trim(), id.getText().toString().trim(), a, cr, variety.getText().toString().trim(), "-",
                                fallow ? "idle" : "ok", fallow || pd.isEmpty() ? null : pd, "", Dates.now());
                    } else {
                        // DATA-01: revision metadata on every change
                        db.exec("UPDATE fields SET area=?, crop=?, variety=?, planting_date=?, status=?, rev=rev+1, updated=? WHERE id=?",
                                a, cr, variety.getText().toString().trim(), fallow || pd.isEmpty() ? null : pd, fallow ? "idle" : "ok", Dates.now(), f.s("id"));
                    }
                    db.audit("field.save", id.getText().toString());
                    refresh();
                }).setNegativeButton("Cancel", null);
        if (f != null) b.setNeutralButton("Delete", (d, w) -> Ui.dialog(this, "Delete " + f.s("id") + "?")
                .setMessage("The field and its activities will be removed.").setPositiveButton("Delete", (x, y) -> {
                    db.exec("DELETE FROM activities WHERE field_id=?", f.s("id"));
                    db.exec("DELETE FROM fields WHERE id=?", f.s("id"));
                    db.audit("field.delete", f.s("id"));
                    refresh();
                }).setNegativeButton("Cancel", null).show());
        b.show();
    }

    private void addCrop() {
        List<Row> fallow = db.rows("SELECT * FROM fields WHERE crop='Fallow' OR planting_date IS NULL");
        if (fallow.isEmpty()) {
            Ui.info(this, "No free field", "All fields have a crop. Add a field or edit an existing one.");
            return;
        }
        fieldDialog(fallow.get(0));
    }

    /** Shared with Crop Diary. */
    void activityDialog(Row a) {
        activityDialog(this, a, null, this::refresh);
    }

    static void activityDialog(BaseActivity ctx, Row a, String defaultField, Runnable done) {
        org.hyf.farming.data.Db db = org.hyf.farming.data.Db.get(ctx);
        LinearLayout f = Ui.form(ctx);
        final String[] type = {a == null ? ACTIVITY_TYPES[0] : a.s("type")};
        TextView t = Ui.text(ctx, "Type: " + type[0] + "  ▾", 15, Ui.pal.text, true);
        t.setPadding(0, Ui.dp(ctx, 8), 0, Ui.dp(ctx, 8));
        t.setOnClickListener(v -> Ui.dialog(ctx, "Activity type").setItems(ACTIVITY_TYPES, (d, w) -> {
            type[0] = ACTIVITY_TYPES[w];
            t.setText("Type: " + type[0] + "  ▾");
        }).show());
        EditText field = Ui.input(ctx, "Field ID", a == null ? (defaultField == null ? "F-01" : defaultField) : a.s("field_id"));
        EditText date = Ui.input(ctx, "Date (yyyy-mm-dd)", a == null ? Dates.today() : a.s("date"));
        EditText desc = Ui.input(ctx, "Description (product, rate, duration…)", a == null ? null : a.s("description"));
        android.widget.CheckBox done1 = new android.widget.CheckBox(ctx);
        done1.setText("Completed");
        done1.setChecked(a == null || a.b("done"));
        for (View v : new View[]{t, field, date, desc, done1}) f.addView(v);
        android.app.AlertDialog.Builder b = Ui.dialog(ctx, a == null ? "Record activity" : "Edit activity").setView(f)
                .setPositiveButton("Save", (d, w) -> {
                    if (Dates.parse(date.getText().toString()) == null) {
                        Ui.toast(ctx, "Date must be yyyy-mm-dd.");
                        return;
                    }
                    if (a == null)
                        db.exec("INSERT INTO activities(field_id, date, type, description, done, created) VALUES(?,?,?,?,?,?)",
                                field.getText().toString().trim(), date.getText().toString().trim(), type[0], desc.getText().toString().trim(),
                                done1.isChecked() ? 1 : 0, Dates.now());
                    else
                        db.exec("UPDATE activities SET field_id=?, date=?, type=?, description=?, done=? WHERE id=?",
                                field.getText().toString().trim(), date.getText().toString().trim(), type[0], desc.getText().toString().trim(),
                                done1.isChecked() ? 1 : 0, a.s("id"));
                    done.run();
                }).setNegativeButton("Cancel", null);
        if (a != null) b.setNeutralButton("Delete", (d, w) -> {
            db.exec("DELETE FROM activities WHERE id=?", a.s("id"));
            done.run();
        });
        b.show();
    }
}
