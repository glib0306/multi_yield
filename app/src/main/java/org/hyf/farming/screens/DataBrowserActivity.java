package org.hyf.farming.screens;

import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.ai.LocalAssistant;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Ui;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** KB-01..KB-04: offline knowledge database with full-text search, filters, chemical manual, bookmarks and history. */
public class DataBrowserActivity extends BaseActivity {
    public static final int TAB_ARTICLES = 0, TAB_CHEMICALS = 1, TAB_BOOKMARKS = 2, TAB_HISTORY = 3;
    private static final int PAGE = 8;

    // KB-02 fields
    public static final String[] CATEGORIES = {"Grain Crops", "Vegetables", "Fruits", "Industrial Crops", "Plant Protection", "Soil Science",
            "Agricultural Chemistry", "Farm Machinery", "Livestock", "Veterinary", "Technology"};
    // KB-01 content kinds
    public static final String[] KINDS = {"Crop reference", "Pesticide manual", "General knowledge", "Trend", "Scientific reference",
            "Technical reference", "Expert Q&A"};
    private static final String[] CAT_ICONS = {"🌾", "🥕", "🍎", "🌿", "🛡️", "🪴",
            "⚗️", "🚜", "🐄", "💉", "⚙️"};

    private String query = "", category = null, kind = null, chemClass = null;
    private int yearFilter = 0; // 0 = all, -10 = last decade, otherwise exact year
    private int page = 0;

    @Override protected String screenTitle() { return "Data Browser"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_cat_crops; }
    @Override protected String screenSubtitle() { return "Agricultural Knowledge Database"; }
    @Override protected String screenIcon() { return "📚"; }
    @Override protected String navKey() { return "browser"; }
    @Override protected String[] tabs() { return new String[]{"📄 Articles", "⚗️ Pesticide Manual", "🔖 Bookmarks", "🕒 History"}; }

    @Override
    protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        String q = getIntent().getStringExtra("query");
        if (q != null) query = q;
        String cat = getIntent().getStringExtra("category");
        if (cat != null) category = cat;
    }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case TAB_CHEMICALS: chemicals(c); break;
            case TAB_BOOKMARKS: bookmarks(c); break;
            case TAB_HISTORY: history(c); break;
            default: articles(c);
        }
    }

    private void articles(LinearLayout c) {
        LinearLayout bar = Ui.hbox(this);
        EditText search = Ui.input(this, "🔍 Search agricultural knowledge…", query);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                query = v.getText().toString().trim();
                page = 0;
                refresh();
                return true;
            }
            return false;
        });
        bar.addView(search, Ui.weight(1));
        bar.addView(Ui.space(this, 6, 1));
        bar.addView(Ui.button(this, "▼ Filter", Ui.pal.primary, v -> filterDialog()));
        c.addView(Ui.margins(bar, 6, 4, 6, 4));
        if (getIntent().getBooleanExtra("focusSearch", false) && query.isEmpty()) {
            search.requestFocus();
            getIntent().removeExtra("focusSearch");
        }

        List<View> stats = list();
        stats.add(Ui.stat(this, "📗", Ui.fmt(db.num("SELECT COUNT(*) FROM articles")), "Documents", Ui.pal.primary));
        stats.add(Ui.stat(this, "⚗️", Ui.fmt(db.num("SELECT COUNT(*) FROM chemicals")), "Manual entries", Ui.ORANGE));
        stats.add(Ui.stat(this, "📖", Ui.fmt(db.num("SELECT COUNT(*) FROM publications")), "Publications", Ui.BLUE));
        stats.add(Ui.stat(this, "🔖", Ui.fmt(db.num("SELECT COUNT(*) FROM bookmarks")), "Bookmarks", Ui.PURPLE));
        c.addView(Ui.grid(this, stats, Ui.cols(this, 4, 2)));

        List<View> chips = list();
        chips.add(Ui.toggle(this, "🌾 All Categories", category == null, v -> {
            category = null;
            page = 0;
            refresh();
        }));
        for (int i = 0; i < CATEGORIES.length; i++) {
            String cat = CATEGORIES[i];
            chips.add(Ui.toggle(this, CAT_ICONS[i] + " " + cat, cat.equals(category), v -> {
                category = cat;
                page = 0;
                refresh();
            }));
        }
        c.addView(Ui.strip(this, chips));

        List<Row> rows = results();
        String filt = (category == null ? "" : category + " · ") + (kind == null ? "" : kind + " · ")
                + (yearFilter == 0 ? "" : yearFilter < 0 ? "Last 10 years · " : yearFilter + " · ");
        LinearLayout card = Ui.section(c, "📄", (query.isEmpty() ? "All documents" : "Results for “" + query + "”")
                + " (" + rows.size() + ")", filt.isEmpty() && query.isEmpty() ? null : "Clear", v -> {
            query = "";
            category = null;
            kind = null;
            yearFilter = 0;
            page = 0;
            refresh();
        });
        if (!filt.isEmpty()) card.addView(Ui.muted(this, "Filters: " + filt.substring(0, filt.length() - 3)));
        int pages = Math.max(1, (rows.size() + PAGE - 1) / PAGE);
        page = Math.min(page, pages - 1);
        for (int i = page * PAGE; i < Math.min(rows.size(), (page + 1) * PAGE); i++) card.addView(articleRow(rows.get(i)));
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No documents match. Try fewer words or clear the filters."));
        LinearLayout pager = Ui.hbox(this);
        pager.addView(Ui.outline(this, "‹ Prev", v -> {
            if (page > 0) {
                page--;
                refresh();
            }
        }));
        TextView pl = Ui.muted(this, "  Page " + (page + 1) + " of " + pages + "  ");
        pager.addView(pl);
        pager.addView(Ui.outline(this, "Next ›", v -> {
            if (page < pages - 1) {
                page++;
                refresh();
            }
        }));
        card.addView(pager);
    }

    private List<Row> results() {
        List<Row> base;
        if (!query.isEmpty()) {
            base = LocalAssistant.search(db, LocalAssistant.terms(query), 500);
        } else base = db.rows("SELECT * FROM articles ORDER BY year DESC, title");
        List<Row> out = new ArrayList<>();
        int now = LocalDate.now().getYear();
        for (Row r : base) {
            if (category != null && !category.equals(r.s("category"))) continue;
            if (kind != null && !kind.equals(r.s("kind"))) continue;
            if (yearFilter < 0 && r.i("year") < now - 9) continue;
            if (yearFilter > 0 && r.i("year") != yearFilter) continue;
            out.add(r);
        }
        return out;
    }

    private View articleRow(Row r) {
        LinearLayout row = Ui.vbox(this);
        row.setBackground(Ui.ripple(Ui.round(0x00FFFFFF, Ui.dp(this, 8))));
        row.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        LinearLayout head = Ui.hbox(this);
        head.addView(Ui.text(this, r.s("title"), 15, Ui.pal.primaryDark, true), Ui.weight(1));
        head.addView(Ui.muted(this, r.s("year") + "  ›"));
        row.addView(head);
        TextView s = Ui.body(this, r.s("summary"));
        s.setMaxLines(2);
        row.addView(s);
        List<View> tags = list();
        tags.add(Ui.chip(this, r.s("crop"), Ui.light(Ui.pal.primary), Ui.pal.primaryDark));
        tags.add(Ui.chip(this, r.s("category"), Ui.light(Ui.BLUE), Ui.BLUE));
        tags.add(Ui.chip(this, r.s("kind"), Ui.light(Ui.PURPLE), Ui.PURPLE));
        if (r.s("status").equals("sample")) tags.add(Ui.chip(this, "Sample · unapproved", Ui.light(Ui.ORANGE), Ui.ORANGE));
        row.addView(Ui.strip(this, tags));
        row.setOnClickListener(v -> ArticleActivity.open(this, r.l("id")));
        LinearLayout wrap = Ui.vbox(this);
        wrap.addView(row);
        wrap.addView(Ui.divider(this));
        return wrap;
    }

    private void filterDialog() {
        LinearLayout f = Ui.form(this);
        f.addView(Ui.title(this, "Content type"));
        List<View> k = list();
        k.add(Ui.toggle(this, "All", kind == null, v -> { kind = null; page = 0; refresh(); }));
        for (String s : KINDS) k.add(Ui.toggle(this, s, s.equals(kind), v -> { kind = s; page = 0; refresh(); }));
        f.addView(Ui.grid(this, k, 2));
        f.addView(Ui.title(this, "Publication year"));
        List<View> y = list();
        y.add(Ui.toggle(this, "All years", yearFilter == 0, v -> { yearFilter = 0; refresh(); }));
        y.add(Ui.toggle(this, "Last 10 years", yearFilter < 0, v -> { yearFilter = -10; refresh(); }));
        for (Row r : db.rows("SELECT DISTINCT year FROM articles ORDER BY year DESC")) {
            int yr = r.i("year");
            y.add(Ui.toggle(this, String.valueOf(yr), yearFilter == yr, v -> { yearFilter = yr; page = 0; refresh(); }));
        }
        f.addView(Ui.grid(this, y, 3));
        f.addView(Ui.muted(this, "Field (category) is chosen from the chips under the search bar."));
        Ui.dialog(this, "Filter").setView(f).setPositiveButton("Done", null).show();
    }

    // ------------------------------------------------------------------ KB-03 chemical manual

    private void chemicals(LinearLayout c) {
        c.addView(Ui.banner(this, "⚠ This manual never overrides the approved product label. Use only products registered for the crop and pest in your jurisdiction.", Ui.RED));
        List<View> chips = list();
        String[] classes = {"Herbicide", "Insecticide", "Fungicide", "Growth promoter"};
        chips.add(Ui.toggle(this, "All classes", chemClass == null, v -> { chemClass = null; refresh(); }));
        for (String s : classes) chips.add(Ui.toggle(this, s, s.equals(chemClass), v -> { chemClass = s; refresh(); }));
        c.addView(Ui.strip(this, chips));
        List<Row> rows = chemClass == null ? db.rows("SELECT * FROM chemicals ORDER BY class, name")
                : db.rows("SELECT * FROM chemicals WHERE class=? ORDER BY name", chemClass);
        String cls = null;
        LinearLayout card = null;
        for (Row r : rows) {
            if (!r.s("class").equals(cls)) {
                cls = r.s("class");
                card = Ui.section(c, "⚗️", cls + "s", null, null);
            }
            card.addView(Ui.listRow(this, null, r.s("name"), r.s("mode") + "\nTargets: " + r.s("targets") + " · Crops: " + r.s("crops"), null,
                    v -> Ui.info(this, r.s("name"), "Class: " + r.s("class") + "\nMode of action: " + r.s("mode") + "\nTargets: " + r.s("targets")
                            + "\nCrops: " + r.s("crops") + "\n\nLabel restrictions: " + r.s("restrictions") + "\n\nJurisdiction: " + r.s("jurisdiction")
                            + "\nRevision: " + r.s("revision") + "\nSource: " + r.s("source"))));
        }
    }

    private void bookmarks(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🔖", "Bookmarks", null, null);
        List<Row> rows = db.rows("SELECT * FROM bookmarks ORDER BY created DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No bookmarks. Open an article and tap Bookmark."));
        for (Row r : rows)
            card.addView(Ui.listRow(this, r.s("kind").equals("article") ? "📄" : "📖", r.s("title"), "Saved " + r.s("created"), null, v -> {
                if (r.s("kind").equals("article")) ArticleActivity.open(this, Long.parseLong(r.s("ref_id")));
                else open(ReferencesActivity.class);
            }));
    }

    private void history(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🕒", "Recently viewed", "Clear", v -> {
            db.exec("DELETE FROM history");
            refresh();
        });
        List<Row> rows = db.rows("SELECT * FROM history ORDER BY id DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "Nothing viewed yet."));
        for (Row r : rows)
            card.addView(Ui.listRow(this, r.s("kind").equals("article") ? "📄" : "📖", r.s("title"), r.s("ts"), null, v -> {
                if (r.s("kind").equals("article")) ArticleActivity.open(this, Long.parseLong(r.s("ref_id")));
                else open(ReferencesActivity.class);
            }));
    }
}
