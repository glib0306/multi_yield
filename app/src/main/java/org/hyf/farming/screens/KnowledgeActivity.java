package org.hyf.farming.screens;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.R;
import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;

import java.util.List;

/** Knowledge Center: curated entry point to the offline knowledge base. */
public class KnowledgeActivity extends BaseActivity {
    @Override protected String screenTitle() { return "Knowledge Center"; }
    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hero_knowledge; }
    @Override protected String screenSubtitle() { return "Agricultural Knowledge, Guides and Best Practices"; }
    @Override protected String screenIcon() { return "📘"; }
    @Override protected String navKey() { return "knowledge"; }
    @Override protected boolean isHome() { return false; }
    @Override protected String[] tabs() { return new String[]{"🏠 Overview", "🌱 Crop Guide", "🐞 Pest & Disease", "🏅 Best Practices", "🔖 My Library"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case 1: list(c, "🌱", "Crop Guide", "SELECT * FROM articles WHERE kind='Crop reference' AND category!='Plant Protection' ORDER BY crop, title"); break;
            case 2: list(c, "🐞", "Pests & Diseases", "SELECT * FROM articles WHERE category='Plant Protection' ORDER BY crop, title"); break;
            case 3: list(c, "🏅", "Best Practices", "SELECT * FROM articles WHERE kind IN ('General knowledge','Technical reference','Pesticide manual') ORDER BY title"); break;
            case 4: library(c); break;
            default: overview(c);
        }
    }

    private void overview(LinearLayout c) {
        LinearLayout bar = Ui.hbox(this);
        EditText s = Ui.input(this, "Search knowledge (e.g. “rice pest”, “fertilizer”, “drip irrigation”)", null);
        s.setSingleLine(true);
        s.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        Runnable go = () -> startActivity(new Intent(this, DataBrowserActivity.class).putExtra("query", s.getText().toString().trim()));
        s.setOnEditorActionListener((v, id, e) -> {
            go.run();
            return true;
        });
        bar.addView(s, Ui.weight(1));
        bar.addView(Ui.space(this, 6, 1));
        bar.addView(Ui.button(this, "Search", Ui.pal.primary, v -> go.run()));
        c.addView(Ui.margins(bar, 6, 4, 6, 4));

        LinearLayout hero = Img.banner(this, R.drawable.img_hero_knowledge, "Agricultural Knowledge Library",
                "Practical, step-by-step knowledge for higher yields and sustainable farming, all available offline.", 150);
        hero.addView(Ui.space(this, 1, 8));
        hero.addView(Ui.chip(this, "📚 " + Ui.fmt(db.num("SELECT COUNT(*) FROM articles")) + " topics · 📴 offline", 0x40FFFFFF, 0xFFFFFFFF),
                new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(Ui.margins(hero, 6, 6, 6, 6));

        LinearLayout cats = Ui.section(c, "📚", "Knowledge Categories", "View All", v -> open(DataBrowserActivity.class));
        List<View> cells = list();
        String[] icons = {"🌾", "🥕", "🍎", "🌿", "🐞", "🪴", "⚗️", "🚜", "🐄", "💉", "⚙️"};
        for (int i = 0; i < DataBrowserActivity.CATEGORIES.length; i++) {
            String cat = DataBrowserActivity.CATEGORIES[i];
            int n = (int) db.num("SELECT COUNT(*) FROM articles WHERE category=?", cat);
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            cell.setBackground(Ui.ripple(Img.cover(this, catImage(cat), 12, 0x00000000, 0x33000000, 0xD9000000)));
            cell.setClipToOutline(true);
            cell.setMinimumHeight(Ui.dp(this, 96));
            Ui.pad(cell, 6);
            cell.addView(Ui.icon(this, icons[i], 22));
            TextView t = Ui.text(this, cat, 12, 0xFFFFFFFF, true);
            t.setGravity(Gravity.CENTER);
            t.setShadowLayer(4, 0, 1, 0xAA000000);
            cell.addView(t);
            cell.addView(Ui.text(this, n + " topics", 11, 0xDDFFFFFF, false));
            cell.setOnClickListener(v -> startActivity(new Intent(this, DataBrowserActivity.class).putExtra("category", cat)));
            cells.add(cell);
        }
        cats.addView(Ui.grid(this, cells, Ui.cols(this, 6, 3)));

        LinearLayout pair = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        pair.setGravity(Gravity.TOP);
        LinearLayout a = Ui.vbox(this), b = Ui.vbox(this);
        pair.addView(a, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        pair.addView(b, Ui.wide(this) ? Ui.weight(1) : Ui.fill());
        c.addView(pair);
        LinearLayout feat = Ui.section(a, "⭐", "Featured Knowledge", null, null);
        for (Row r : db.rows("SELECT * FROM articles WHERE crop='Rice' ORDER BY year DESC, id LIMIT 3"))
            feat.addView(Img.row(this, Img.topic(r.s("category"), r.s("crop"), r.s("title")), r.s("title"), r.s("summary"), null, v -> ArticleActivity.open(this, r.l("id"))));
        LinearLayout pop = Ui.section(b, "🔥", "Popular Topics", null, null);
        int i = 1;
        for (Row r : db.rows("SELECT * FROM articles ORDER BY views DESC, year DESC LIMIT 5"))
            pop.addView(Ui.listRow(this, String.valueOf(i++), r.s("title"), r.s("views") + " views", null, v -> ArticleActivity.open(this, r.l("id"))));

        List<View> res = list();
        res.add(resource("📝", "Step-by-Step Guides", v -> selectTab(3)));
        res.add(resource("📑", "Reference Documents", v -> open(ReferencesActivity.class)));
        res.add(resource("⚗️", "Pesticide Manual", v -> open(DataBrowserActivity.class, DataBrowserActivity.TAB_CHEMICALS)));
        res.add(resource("📥", "Offline Knowledge Pack", v -> Ui.info(this, "Offline knowledge packs",
                "New and updated knowledge is delivered by the institute as signed .hyfdata packages. Copy the package to this device by USB or SD card, "
                        + "then import it from Data Import / Export. Signature, schema, size and paths are checked before anything is changed.")));
        c.addView(Ui.grid(this, res, Ui.cols(this, 4, 2)));
    }

    /** Picture for a knowledge category tile. */
    static int catImage(String cat) {
        switch (cat) {
            case "Grain Crops": return R.drawable.img_crop_rice;
            case "Vegetables": return R.drawable.img_crop_tomato;
            case "Fruits": return R.drawable.img_cat_crops;
            case "Industrial Crops": return R.drawable.img_crop_wheat;
            case "Plant Protection": return R.drawable.img_cat_pests;
            case "Soil Science": return R.drawable.img_cat_soil;
            case "Agricultural Chemistry": return R.drawable.img_p_npk;
            case "Farm Machinery": return R.drawable.img_cat_farmops;
            case "Livestock": return R.drawable.img_aerial;
            case "Veterinary": return R.drawable.img_cat_postharvest;
            case "Technology": return R.drawable.img_robot;
            default: return Img.topic(cat, null, null);
        }
    }

    private View resource(String icon, String label, View.OnClickListener l) {
        LinearLayout r = Ui.hbox(this);
        r.setBackground(Ui.ripple(Ui.roundStroke(Ui.pal.card, Ui.dp(this, 12), Ui.pal.line, 1)));
        Ui.pad(r, 10);
        r.addView(Ui.icon(this, icon, 26));
        r.addView(Ui.space(this, 8, 1));
        r.addView(Ui.text(this, label, 14, Ui.pal.text, true), Ui.weight(1));
        r.setOnClickListener(l);
        return r;
    }

    private void list(LinearLayout c, String icon, String title, String sql) {
        LinearLayout card = Ui.section(c, icon, title, null, null);
        String crop = null;
        for (Row r : db.rows(sql)) {
            if (!r.s("crop").equals(crop)) {
                crop = r.s("crop");
                TextView h = Ui.text(this, crop, 13, Ui.pal.primary, true);
                h.setPadding(0, Ui.dp(this, 8), 0, 0);
                card.addView(h);
            }
            card.addView(Ui.listRow(this, null, r.s("title"), r.s("summary"), null, v -> ArticleActivity.open(this, r.l("id"))));
        }
    }

    private void library(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🔖", "My Library", null, null);
        List<Row> rows = db.rows("SELECT * FROM bookmarks ORDER BY created DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "Bookmark articles and publications to collect them here."));
        for (Row r : rows)
            card.addView(Ui.listRow(this, r.s("kind").equals("article") ? "📄" : "📖", r.s("title"), r.s("created"), null, v -> {
                if (r.s("kind").equals("article")) ArticleActivity.open(this, Long.parseLong(r.s("ref_id")));
                else open(ReferencesActivity.class);
            }));
    }
}
