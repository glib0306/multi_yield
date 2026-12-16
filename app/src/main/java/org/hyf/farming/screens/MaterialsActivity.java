package org.hyf.farming.screens;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Licensing;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Photos;
import org.hyf.farming.R;
import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;

import java.io.File;
import java.util.List;

/**
 * MAT-01..MAT-03: approved catalog, product registration (pending institutional approval) and purchase / wanted requests.
 * Orders and stock are never shown as confirmed until reconciled by the institution.
 */
public class MaterialsActivity extends BaseActivity {
    public static final String[] CATEGORIES = {"Seeds", "Fertilizers", "Pesticides", "Growth Regulators", "Farm Machinery", "Irrigation & Water",
            "Tools & Equipment", "Livestock Supplies", "Packaging & Storage", "Other Materials"};
    private String category = null, query = "";
    // registration form state survives refreshes
    private String imgPath;
    private Bitmap img;

    @Override protected String screenTitle() { return "Materials Exchange"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_market; }
    @Override protected String screenSubtitle() { return "Agricultural Inputs, Equipment and Resources"; }
    @Override protected String screenIcon() { return "🛒"; }
    @Override protected String navKey() { return "materials"; }
    @Override protected String[] tabs() { return new String[]{"🛒 Marketplace", "➕ Register Product", "📋 My Requests", "📦 My Products"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case 1: register(c); break;
            case 2: requests(c); break;
            case 3: myProducts(c); break;
            default: market(c);
        }
        account(c);
    }

    private void market(LinearLayout c) {
        EditText s = Ui.input(this, "🔍 Search materials (e.g. seed, fertilizer, sprayer…)", query);
        s.setSingleLine(true);
        s.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        s.setOnEditorActionListener((v, id, e) -> {
            query = v.getText().toString().trim();
            refresh();
            return true;
        });
        c.addView(Ui.margins(s, 6, 4, 6, 4));
        List<View> chips = list();
        chips.add(Ui.toggle(this, "All Products", category == null, v -> { category = null; refresh(); }));
        for (String cat : CATEGORIES) chips.add(Ui.toggle(this, cat, cat.equals(category), v -> { category = cat; refresh(); }));
        c.addView(Ui.strip(this, chips));
        String updated = db.scalar("SELECT MAX(created) FROM products WHERE mine=0");
        c.addView(Ui.banner(this, "Catalog: institute-approved products (sample). Last update " + (updated == null ? "-" : updated)
                + ". Prices and stock are as of that update and are confirmed only at reconciliation.", Ui.BLUE));

        StringBuilder sql = new StringBuilder("SELECT * FROM products WHERE status='approved'");
        List<Object> args = new java.util.ArrayList<>();
        if (category != null) {
            sql.append(" AND category=?");
            args.add(category);
        }
        if (!query.isEmpty()) {
            sql.append(" AND (name LIKE ? OR category LIKE ? OR specs LIKE ?)");
            for (int i = 0; i < 3; i++) args.add("%" + query + "%");
        }
        sql.append(" ORDER BY category, name");
        List<Row> rows = db.rows(sql.toString(), args.toArray());
        LinearLayout card = Ui.section(c, "⭐", "Products (" + rows.size() + ")", null, null);
        List<View> cells = list();
        for (Row r : rows) cells.add(productCard(r));
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No products match."));
        card.addView(Ui.grid(this, cells, Ui.cols(this, 4, 2)));
    }

    private View productCard(Row r) {
        LinearLayout box = Ui.vbox(this);
        box.setBackground(Ui.ripple(Ui.roundStroke(Ui.pal.card, Ui.dp(this, 12), Ui.pal.line, 1)));
        Ui.pad(box, 8);
        box.setElevation(Ui.dp(this, 1.5f));
        if (!r.s("image").isEmpty() && new File(r.s("image")).exists()) {
            ImageView iv = new ImageView(this);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            iv.setImageBitmap(BitmapFactory.decodeFile(r.s("image"), o));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            box.addView(iv, Ui.lp(android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 84)));
        } else {
            box.addView(Img.photo(this, Img.product(r.s("name"), r.s("category")), 104, 10));
        }
        TextView n = Ui.text(this, r.s("name"), 14, Ui.pal.text, true);
        n.setGravity(Gravity.CENTER);
        n.setMinLines(2);
        box.addView(n);
        TextView p = Ui.text(this, Ui.money(r.d("price")) + " / " + r.s("unit"), 15, Ui.RED, true);
        p.setGravity(Gravity.CENTER);
        box.addView(p);
        TextView m = Ui.muted(this, "Stock " + r.s("stock") + " · " + r.s("company") + "\nMfd " + r.s("mfg_date"));
        m.setGravity(Gravity.CENTER);
        box.addView(m);
        box.addView(Ui.space(this, 1, 4));
        box.addView(Ui.button(this, "🛒 Request", Ui.pal.primary, v -> requestDialog(r)));
        box.setOnClickListener(v -> details(r));
        return box;
    }

    private void details(Row r) {
        Ui.dialog(this, r.s("name")).setMessage("Category: " + r.s("category") + "\nPrice: " + Ui.money(r.d("price")) + " / " + r.s("unit")
                + "\nStock: " + r.s("stock") + " (as of last catalog update)\nCompany: " + r.s("company") + "\nManufactured: " + r.s("mfg_date")
                + "\n\nSpecifications: " + r.s("specs") + "\n\nRegistration no.: " + r.s("reg_no") + "\nRegistration date: " + r.s("reg_date")
                + (r.s("certificate").isEmpty() ? "" : "\nQuality certificate: " + r.s("certificate")) + "\nContact: " + r.s("contact"))
                .setPositiveButton("Request", (d, w) -> requestDialog(r)).setNegativeButton("Close", null).show();
    }

    private void requestDialog(Row r) {
        if (!Licensing.entitled(this, "request")) {
            Ui.info(this, "License required", "Purchase requests need an active Request license. Import one under My Account › License.");
            return;
        }
        LinearLayout f = Ui.form(this);
        EditText qty = Ui.number(this, "Quantity (" + r.s("unit") + ")", "1");
        EditText note = Ui.input(this, "Message (delivery, variety, timing…)", null);
        f.addView(Ui.muted(this, r.s("name") + " · " + Ui.money(r.d("price")) + " / " + r.s("unit")));
        f.addView(qty);
        f.addView(note);
        Ui.dialog(this, "Purchase request").setView(f).setPositiveButton("Create", (d, w) -> {
            double q;
            try {
                q = Double.parseDouble(qty.getText().toString());
            } catch (NumberFormatException e) {
                q = 0;
            }
            if (q <= 0) {
                Ui.toast(this, "Quantity must be greater than zero.");
                return;
            }
            db.exec("INSERT INTO requests(kind, product_id, product_name, qty, unit, note, status, created) VALUES('purchase',?,?,?,?,?,?,?)",
                    r.s("id"), r.s("name"), q, r.s("unit"), note.getText().toString(), "Pending reconciliation", Dates.now());
            db.audit("request.create", r.s("name") + " x" + q);
            Ui.toast(this, "Request created. Pending institutional reconciliation.");
            refresh();
        }).setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ MAT-02 registration

    private void register(LinearLayout c) {
        boolean lic = licenseBanner(c, "registration", "Product Registration");
        LinearLayout f = Ui.section(c, "➕", "Register a product", null, null);
        f.addView(Ui.muted(this, "Registered products are published in shared catalogs only after institutional approval."));
        EditText name = Ui.input(this, "Product name *", null);
        TextView catLabel = Ui.text(this, "Category: " + (category == null ? CATEGORIES[0] : category), 14, Ui.pal.text, true);
        final String[] cat = {category == null ? CATEGORIES[0] : category};
        catLabel.setOnClickListener(v -> Ui.dialog(this, "Category").setItems(CATEGORIES, (d, w) -> {
            cat[0] = CATEGORIES[w];
            catLabel.setText("Category: " + cat[0] + "  ▾");
        }).show());
        catLabel.setText("Category: " + cat[0] + "  ▾");
        catLabel.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        EditText price = Ui.number(this, "Unit price ($) *", null);
        EditText qty = Ui.number(this, "Quantity *", null);
        EditText unit = Ui.input(this, "Unit (kg, bag, unit…) *", null);
        EditText contact = Ui.input(this, "Contact *", Prefs.str(this, "name", ""));
        EditText details = Ui.input(this, "Details / specifications", null);
        EditText cert = Ui.input(this, "Quality certificate number", null);
        for (View v : new View[]{name, catLabel, price, qty, unit, contact, details, cert}) f.addView(v);
        LinearLayout imgRow = Ui.hbox(this);
        if (img != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(img);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            imgRow.addView(iv, Ui.lp(Ui.dp(this, 72), Ui.dp(this, 72)));
            imgRow.addView(Ui.space(this, 8, 1));
        }
        imgRow.addView(Ui.outline(this, "📷 Take photo", v -> Photos.capture(this, (b, p) -> { img = b; imgPath = p; refresh(); })));
        imgRow.addView(Ui.space(this, 6, 1));
        imgRow.addView(Ui.outline(this, "🖼️ Choose", v -> Photos.pick(this, (b, p) -> { img = b; imgPath = p; refresh(); })));
        f.addView(imgRow);
        f.addView(Ui.space(this, 1, 8));
        f.addView(Ui.button(this, "Submit for approval", Ui.pal.primary, v -> {
            if (!lic) {
                Ui.info(this, "License required", "Product registration needs an active Product Registration license.");
                return;
            }
            double pr, q;
            try {
                pr = Double.parseDouble(price.getText().toString());
                q = Double.parseDouble(qty.getText().toString());
            } catch (NumberFormatException e) {
                pr = -1;
                q = -1;
            }
            if (name.getText().toString().trim().isEmpty() || unit.getText().toString().trim().isEmpty()
                    || contact.getText().toString().trim().isEmpty() || pr < 0 || q <= 0) {
                Ui.toast(this, "Fill in all required (*) fields with valid values.");
                return;
            }
            db.exec("INSERT INTO products(name, category, price, unit, stock, company, mfg_date, reg_no, reg_date, contact, specs, icon, certificate, status, mine, image, created)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,1,?,?)",
                    name.getText().toString().trim(), cat[0], pr, unit.getText().toString().trim(), (int) q, Prefs.str(this, "name", "Me"),
                    Dates.today(), "", "", contact.getText().toString().trim(), details.getText().toString().trim(), "📦",
                    cert.getText().toString().trim(), "Pending approval", imgPath == null ? "" : imgPath, Dates.now());
            db.audit("product.register", name.getText().toString().trim());
            img = null;
            imgPath = null;
            Ui.toast(this, "Submitted. Pending institutional approval.");
            selectTab(3);
        }));
    }

    // ------------------------------------------------------------------ MAT-03 requests

    private void requests(LinearLayout c) {
        LinearLayout card = Ui.section(c, "📋", "My purchase & wanted requests", "Publish wanted item", v -> wantedDialog());
        List<Row> rows = db.rows("SELECT * FROM requests ORDER BY id DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No requests yet. Use Request on a product, or publish a wanted item."));
        for (Row r : rows) {
            LinearLayout row = Ui.hbox(this);
            row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            LinearLayout t = Ui.vbox(this);
            t.addView(Ui.text(this, (r.s("kind").equals("wanted") ? "🔎 Wanted: " : "🛒 ") + r.s("product_name"), 14, Ui.pal.text, true));
            t.addView(Ui.muted(this, Ui.fmt(r.d("qty")) + " " + r.s("unit") + " · " + r.s("created") + (r.s("note").isEmpty() ? "" : "\n" + r.s("note"))));
            row.addView(t, Ui.weight(1));
            row.addView(Ui.chip(this, r.s("status"), Ui.light(Ui.ORANGE), Ui.ORANGE));
            row.setOnLongClickListener(v -> {
                Ui.dialog(this, "Cancel request?").setPositiveButton("Cancel request", (d, w) -> {
                    db.exec("UPDATE requests SET status='Cancelled' WHERE id=?", r.s("id"));
                    refresh();
                }).setNegativeButton("Keep", null).show();
                return true;
            });
            card.addView(row);
            card.addView(Ui.divider(this));
        }
        card.addView(Ui.muted(this, "Requests are exported to the institution in a .hyfmarket exchange. Long-press a request to cancel it."));
    }

    private void wantedDialog() {
        if (!Licensing.entitled(this, "request")) {
            Ui.info(this, "License required", "Publishing wanted items needs an active Request license.");
            return;
        }
        LinearLayout f = Ui.form(this);
        EditText what = Ui.input(this, "Item wanted", null);
        EditText qty = Ui.number(this, "Quantity", "1");
        EditText unit = Ui.input(this, "Unit", "unit");
        EditText note = Ui.input(this, "Details", null);
        for (View v : new View[]{what, qty, unit, note}) f.addView(v);
        Ui.dialog(this, "Publish wanted item").setView(f).setPositiveButton("Submit", (d, w) -> {
            if (what.getText().toString().trim().isEmpty()) return;
            double q;
            try {
                q = Double.parseDouble(qty.getText().toString());
            } catch (NumberFormatException e) {
                q = 1;
            }
            db.exec("INSERT INTO requests(kind, product_name, qty, unit, note, status, created) VALUES('wanted',?,?,?,?,?,?)",
                    what.getText().toString().trim(), q, unit.getText().toString(), note.getText().toString(), "Pending approval", Dates.now());
            refresh();
        }).setNegativeButton("Cancel", null).show();
    }

    private void myProducts(LinearLayout c) {
        LinearLayout card = Ui.section(c, "📦", "My registered products", null, null);
        List<Row> rows = db.rows("SELECT * FROM products WHERE mine=1 ORDER BY id DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "You have not registered any products."));
        for (Row r : rows)
            card.addView(Ui.listRow(this, "📦", r.s("name"), r.s("category") + " · " + Ui.money(r.d("price")) + "/" + r.s("unit")
                    + " · qty " + r.s("stock") + "\nStatus: " + r.s("status"), null, v -> details(r)));
    }

    private void account(LinearLayout c) {
        List<View> s = list();
        s.add(Ui.stat(this, "👤", Ui.money(db.balance()), "Balance (provisional)", Ui.pal.primary));
        s.add(Ui.stat(this, "📋", Ui.fmt(db.num("SELECT COUNT(*) FROM requests WHERE kind='purchase' AND status!='Cancelled'")), "My Orders", Ui.BLUE));
        s.add(Ui.stat(this, "🛒", Ui.fmt(db.num("SELECT COUNT(*) FROM requests WHERE kind='wanted' AND status!='Cancelled'")), "My Requests", Ui.ORANGE));
        s.add(Ui.stat(this, "📦", Ui.fmt(db.num("SELECT COUNT(*) FROM products WHERE mine=1")), "My Products", Ui.PURPLE));
        c.addView(Ui.grid(this, s, Ui.cols(this, 4, 2)));
    }
}
