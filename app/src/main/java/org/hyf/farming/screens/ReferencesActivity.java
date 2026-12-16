package org.hyf.farming.screens;

import android.view.View;
import android.widget.LinearLayout;

import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Ui;

import java.time.LocalDate;
import java.util.List;

/** LIB-01: textbooks, reference books, magazines and monographs, sorted chronologically or by local popularity. */
public class ReferencesActivity extends BaseActivity {
    private static final String[] TYPES = {"Textbook", "Reference Book", "Magazine", "Monograph"};
    private boolean byPopularity = false;

    @Override protected String screenTitle() { return "References"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hero_knowledge; }
    @Override protected String screenSubtitle() { return "Textbooks, Journals, Monographs & Library"; }
    @Override protected String screenIcon() { return "📖"; }
    @Override protected String navKey() { return "references"; }
    @Override protected String[] tabs() { return new String[]{"📗 Textbooks", "📘 Reference Books", "📰 Magazines", "📙 Monographs"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        List<View> chips = list();
        chips.add(Ui.toggle(this, "Newest first", !byPopularity, v -> { byPopularity = false; refresh(); }));
        chips.add(Ui.toggle(this, "Most popular", byPopularity, v -> { byPopularity = true; refresh(); }));
        c.addView(Ui.strip(this, chips));

        String type = TYPES[tab];
        List<Row> rows = db.rows("SELECT * FROM publications WHERE type=? ORDER BY " + (byPopularity ? "popularity DESC" : "published DESC"), type);
        LinearLayout card = Ui.section(c, "📚", type + "s (" + rows.size() + ")", null, null);
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No publications of this type. Import .hyfbook packages to add more."));
        int year = LocalDate.now().getYear();
        for (Row r : rows) {
            boolean recent = r.i("year") >= year - 1;
            boolean licensed = r.b("licensed");
            String badge = licensed ? "🔒 Licensed" : "Free";
            card.addView(Ui.listRow(this, licensed ? "🔒" : "📖", r.s("title"),
                    r.s("authors") + " · " + r.s("publisher") + " · " + r.s("year") + " · " + r.s("pages") + " pp",
                    badge + "\n★ " + r.s("popularity"), v -> details(r, licensed, recent)));
        }
        c.addView(Ui.banner(this, "Publication billing: the proposed rule for publications less than one year old is pending confirmation. Licensed items need a .hyfbook package or license.", Ui.GREY));
    }

    private void details(Row r, boolean licensed, boolean recent) {
        db.exec("UPDATE publications SET popularity=popularity+1 WHERE id=?", r.s("id"));
        db.history("publication", r.s("id"), r.s("title"));
        boolean bm = db.isBookmarked("publication", r.s("id"));
        java.io.File file = r.s("file").isEmpty() ? null : new java.io.File(r.s("file"));
        boolean readable = file != null && file.exists();
        String msg = r.s("summary") + "\n\nType: " + r.s("type") + "\nAuthors: " + r.s("authors") + "\nPublisher: " + r.s("publisher")
                + "\nPublished: " + r.s("published") + "\nPages: " + r.s("pages")
                + (readable ? "\n\nFull text is on this device (from its .hyfbook package)."
                : licensed ? "\n\n🔒 Licensed publication" + (recent ? " (less than one year old)" : "")
                + ". Full text becomes available after importing its .hyfbook package with publication rights."
                : "\n\nFull text is delivered in the institute's .hyfbook package. This device holds the catalog entry.");
        android.app.AlertDialog.Builder b = Ui.dialog(this, r.s("title")).setMessage(msg);
        if (readable) b.setNegativeButton("Read", (d, w) -> org.hyf.farming.ui.DocViewer.open(this, file, r.s("title")));
        b.setPositiveButton("Close", (d, w) -> refresh())
                .setNeutralButton(bm ? "Remove bookmark" : "Bookmark", (d, w) -> {
                    db.toggleBookmark("publication", r.s("id"), r.s("title"));
                    refresh();
                }).show();
    }
}
