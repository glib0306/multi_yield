package org.hyf.farming.screens;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Ui;

import java.util.List;

/** KB-04 offline document viewer with bookmark and copy. */
public class ArticleActivity extends BaseActivity {
    private Row article;

    public static void open(Context c, long id) {
        c.startActivity(new Intent(c, ArticleActivity.class).putExtra("id", id));
    }

    @Override
    protected void onCreate(android.os.Bundle b) {
        article = org.hyf.farming.data.Db.get(this).row("SELECT * FROM articles WHERE id=?", getIntent().getLongExtra("id", -1));
        super.onCreate(b);
        if (article != null) {
            db.exec("UPDATE articles SET views=views+1 WHERE id=?", article.s("id"));
            db.history("article", article.s("id"), article.s("title"));
        }
    }

    @Override protected String screenTitle() { return article == null ? "Document" : article.s("category"); }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_cat_crops; }
    @Override protected String screenSubtitle() { return article == null ? "" : article.s("kind") + " · " + article.s("year"); }
    @Override protected String screenIcon() { return "📄"; }
    @Override protected String navKey() { return "browser"; }

    @Override
    protected void build(LinearLayout c, int tab) {
        if (article == null) {
            c.addView(Ui.banner(this, "This document is no longer available.", Ui.RED));
            return;
        }
        if (article.s("status").equals("sample"))
            c.addView(Ui.banner(this, "Sample content · not yet approved by the institute. Verify before use.", Ui.ORANGE));
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, article.s("title"), 22, Ui.pal.primaryDark, true));
        card.addView(Ui.space(this, 1, 4));
        List<View> tags = list();
        for (String t : article.s("tags").split(" ")) if (!t.isEmpty()) tags.add(Ui.chip(this, t, Ui.pal.primaryLight, Ui.pal.primaryDark));
        card.addView(Ui.strip(this, tags));
        TextView sum = Ui.text(this, article.s("summary"), 15, Ui.pal.text, true);
        sum.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        card.addView(sum);
        for (String para : article.s("body").split("(?<=\\.) (?=[A-Z][a-z]+( [a-z]+)?: )")) {
            TextView p = Ui.body(this, para.trim());
            p.setLineSpacing(0, 1.25f);
            p.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            p.setTextIsSelectable(true);
            card.addView(p);
        }
        card.addView(Ui.divider(this));
        card.addView(Ui.kv(this, "Crop", article.s("crop")));
        card.addView(Ui.kv(this, "Field", article.s("category")));
        card.addView(Ui.kv(this, "Type", article.s("kind")));
        card.addView(Ui.kv(this, "Year", article.s("year")));
        card.addView(Ui.kv(this, "Views", article.s("views")));
        card.addView(Ui.muted(this, "Source: " + article.s("source")));
        boolean bm = db.isBookmarked("article", article.s("id"));
        card.addView(Ui.buttonRow(this,
                Ui.button(this, bm ? "🔖 Bookmarked" : "🔖 Bookmark", bm ? Ui.GREY : Ui.pal.primary, v -> {
                    boolean on = db.toggleBookmark("article", article.s("id"), article.s("title"));
                    Ui.toast(this, on ? "Bookmarked" : "Bookmark removed");
                    refresh();
                }),
                Ui.outline(this, "📋 Copy", v -> Ui.copy(this, article.s("title"),
                        article.s("title") + "\n\n" + article.s("summary") + "\n\n" + article.s("body") + "\n\nSource: " + article.s("source"))),
                Ui.outline(this, "💬 Ask about this", v -> startActivity(new Intent(this, QuestionActivity.class)))));
        c.addView(card);

        LinearLayout rel = Ui.section(c, "🔗", "Related", null, null);
        for (Row r : db.rows("SELECT id, title, kind FROM articles WHERE id!=? AND (crop=? OR category=?) ORDER BY year DESC LIMIT 4",
                article.s("id"), article.s("crop"), article.s("category")))
            rel.addView(Ui.listRow(this, "📄", r.s("title"), r.s("kind"), null, v -> open(this, r.l("id"))));
    }
}
