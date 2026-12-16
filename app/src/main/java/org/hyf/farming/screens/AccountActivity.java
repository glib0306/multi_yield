package org.hyf.farming.screens;

import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.core.Crypto;
import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Licensing;
import org.hyf.farming.core.Packages;
import org.hyf.farming.core.Palette;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Row;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Docs;
import org.hyf.farming.ui.Photos;
import org.hyf.farming.ui.Ui;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** ACC-01..ACC-03, LIC-01..LIC-04, SEC-01/SEC-03 and UI-07 settings. */
public class AccountActivity extends BaseActivity {
    public static final int TAB_PROFILE = 0, TAB_LICENSE = 1, TAB_SECURITY = 2, TAB_PREFERENCES = 3, TAB_HELP = 4;

    /** Placeholder: the final institute name and contact details are an open decision in the SRS. */
    public static final String INSTITUTE_CONTACT = "Agricultural Institute (name to be confirmed)\n"
            + "Contact details to be confirmed before release.\nVisit your local extension office for help.";

    public static final String[] CATEGORIES = {"Farmer", "Technician", "Researcher", "Student", "Other"};

    private static boolean signedIn = false;
    private static int failures = 0;
    private static long lockedUntil = 0;

    @Override protected String screenTitle() { return "My Account"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_hdr_sunrise; }
    @Override protected String screenSubtitle() { return "Profile, License, Security and Preferences"; }
    @Override protected String screenIcon() { return "👤"; }
    @Override protected String navKey() { return "account"; }
    @Override protected String[] tabs() { return new String[]{"👤 Profile", "👑 License", "🛡️ Security", "⚙️ Preferences", "❓ Help & Feedback"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        String clock = Licensing.clockMessage(this);
        if (clock != null) c.addView(Ui.banner(this, "⏰ " + clock, Ui.RED));
        switch (tab) {
            case TAB_LICENSE: license(c); break;
            case TAB_SECURITY: security(c); break;
            case TAB_PREFERENCES: preferences(c); break;
            case TAB_HELP: help(c); break;
            default: profile(c);
        }
    }

    // ------------------------------------------------------------------ profile

    private void profile(LinearLayout c) {
        if (!Prefs.registered(this)) {
            register(c);
            return;
        }
        LinearLayout card = Ui.section(c, "👤", "Account Profile", signedIn ? "Edit Profile" : "Sign in", v -> {
            if (signedIn) editProfile();
            else signIn(this::refresh);
        });
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.TOP);
        String photo = Prefs.str(this, "photo", null);
        if (photo != null && new File(photo).exists()) {
            ImageView iv = new ImageView(this);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            iv.setImageBitmap(BitmapFactory.decodeFile(photo, o));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            iv.setBackground(Ui.round(Ui.pal.primaryLight, Ui.dp(this, 48)));
            row.addView(iv, Ui.lp(Ui.dp(this, 96), Ui.dp(this, 96)));
        } else row.addView(Ui.iconCircle(this, "🧑‍🌾", Ui.pal.primaryLight, 96));
        row.addView(Ui.space(this, 14, 1));
        LinearLayout info = Ui.vbox(this);
        info.addView(Ui.text(this, Prefs.str(this, "name", "-"), 22, Ui.pal.text, true));
        info.addView(Ui.kv(this, "Installation ID", Prefs.installationId(this)));
        info.addView(Ui.kv(this, "Category", Prefs.str(this, "category", "-")));
        info.addView(Ui.kv(this, "Affiliation", Prefs.str(this, "affiliation", "-")));
        info.addView(Ui.kv(this, "Birth date", Prefs.str(this, "birth", "-")));
        info.addView(Ui.kv(this, "Member since", Prefs.str(this, "registered", "-")));
        info.addView(Ui.kv(this, "Session", signedIn ? "✅ Signed in" : "🔒 Signed out"));
        row.addView(info, Ui.weight(1));
        card.addView(row);
        if (signedIn) card.addView(Ui.buttonRow(this,
                Ui.outline(this, "📷 Change photo", v -> Photos.capture(this, (b, p) -> { Prefs.setStr(this, "photo", p); refresh(); })),
                Ui.outline(this, "🖼️ Choose photo", v -> Photos.pick(this, (b, p) -> { Prefs.setStr(this, "photo", p); refresh(); }))));

        LinearLayout bal = Ui.section(c, "💰", "Balance & settlement history", signedIn ? "Import voucher" : null, v -> importAny());
        bal.addView(Ui.text(this, Ui.money(db.balance()), 26, Ui.pal.primaryDark, true));
        double prov = db.num("SELECT COUNT(*) FROM ledger WHERE status='provisional'");
        if (prov > 0) bal.addView(Ui.muted(this, "Includes provisional entries awaiting institutional reconciliation."));
        if (!signedIn) bal.addView(Ui.muted(this, "Sign in to see the settlement history."));
        else {
            List<String[]> rows = new ArrayList<>();
            for (Row r : db.rows("SELECT * FROM ledger ORDER BY ts DESC"))
                rows.add(new String[]{r.s("ts"), r.s("description"), (r.d("amount") >= 0 ? "+" : "") + Ui.money(r.d("amount")), r.s("status")});
            bal.addView(Ui.table(this, new String[]{"Date", "Description", "Amount", "Status"}, rows, new float[]{1.2f, 1.6f, 0.9f, 1f}, null));
        }

        LinearLayout dev = Ui.section(c, "📱", "This device", null, null);
        dev.addView(Ui.kv(this, "Model", Build.MANUFACTURER + " " + Build.MODEL));
        dev.addView(Ui.kv(this, "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"));
        dev.addView(Ui.kv(this, "App version", "1.0.0 (offline edition)"));
        dev.addView(Ui.muted(this, "The installation ID identifies this installation for licenses and requests. It is not a password."));
    }

    private void register(LinearLayout c) {
        LinearLayout f = Ui.section(c, "📝", "Register this installation", null, null);
        f.addView(Ui.muted(this, "Registration is local. Only the fields needed for licenses and consultations are collected. Fields marked * are required."));
        f.addView(Ui.kv(this, "Installation ID", Prefs.installationId(this)));
        EditText name = Ui.input(this, "Full name *", null);
        EditText birth = Ui.input(this, "Birth date (yyyy-mm-dd, optional)", null);
        EditText aff = Ui.input(this, "Affiliation (cooperative, farm, institute)", null);
        final String[] cat = {CATEGORIES[0]};
        TextView catV = Ui.text(this, "Category: " + cat[0] + "  ▾", 15, Ui.pal.text, true);
        catV.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        catV.setOnClickListener(v -> Ui.dialog(this, "Category").setItems(CATEGORIES, (d, w) -> {
            cat[0] = CATEGORIES[w];
            catV.setText("Category: " + cat[0] + "  ▾");
        }).show());
        EditText p1 = Ui.password(this, "Password * (min. 8 characters)");
        EditText p2 = Ui.password(this, "Repeat password *");
        for (View v : new View[]{name, birth, aff, catV, p1, p2}) f.addView(v);
        f.addView(Ui.button(this, "Register", Ui.pal.primary, v -> {
            String n = name.getText().toString().trim(), b = birth.getText().toString().trim(), a = p1.getText().toString();
            if (n.isEmpty()) { Ui.toast(this, "Enter your name."); return; }
            if (!b.isEmpty() && Dates.parse(b) == null) { Ui.toast(this, "Birth date must be yyyy-mm-dd."); return; }
            if (a.length() < 8 || !a.equals(p2.getText().toString())) { Ui.toast(this, "Passwords must match and have at least 8 characters."); return; }
            try {
                Prefs.setStr(this, "pw_hash", Crypto.hashPassword(a));
            } catch (Exception e) {
                Ui.info(this, "Registration failed", String.valueOf(e.getMessage()));
                return;
            }
            Prefs.setStr(this, "name", n);
            Prefs.setStr(this, "birth", b);
            Prefs.setStr(this, "affiliation", aff.getText().toString().trim());
            Prefs.setStr(this, "category", cat[0]);
            Prefs.setStr(this, "registered", Dates.today());
            db.audit("account.register", n);
            signedIn = true;
            Ui.toast(this, "Registered");
            refresh();
        }));
    }

    private void signIn(Runnable ok) {
        if (System.currentTimeMillis() < lockedUntil) {
            Ui.info(this, "Locked", "Too many failed attempts. Try again in " + ((lockedUntil - System.currentTimeMillis()) / 1000 + 1) + " seconds.");
            return;
        }
        LinearLayout f = Ui.form(this);
        EditText pw = Ui.password(this, "Password");
        f.addView(pw);
        Ui.dialog(this, "Sign in").setView(f).setPositiveButton("Sign in", (d, w) -> {
            if (Crypto.checkPassword(pw.getText().toString(), Prefs.str(this, "pw_hash", ""))) {
                signedIn = true;
                failures = 0;
                db.audit("account.signin", "ok");
                ok.run();
            } else {
                failures++;
                db.audit("account.signin", "failed");
                if (failures >= 5) {
                    lockedUntil = System.currentTimeMillis() + 30000L * (failures - 4);
                    Ui.toast(this, "Wrong password. Locked for a while.");
                } else Ui.toast(this, "Wrong password.");
            }
        }).setNegativeButton("Cancel", null).show();
    }

    private void editProfile() {
        LinearLayout f = Ui.form(this);
        EditText name = Ui.input(this, "Full name", Prefs.str(this, "name", ""));
        EditText birth = Ui.input(this, "Birth date (yyyy-mm-dd)", Prefs.str(this, "birth", ""));
        EditText aff = Ui.input(this, "Affiliation", Prefs.str(this, "affiliation", ""));
        final String[] cat = {Prefs.str(this, "category", CATEGORIES[0])};
        TextView catV = Ui.text(this, "Category: " + cat[0] + "  ▾", 15, Ui.pal.text, true);
        catV.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        catV.setOnClickListener(v -> Ui.dialog(this, "Category").setItems(CATEGORIES, (d, w) -> {
            cat[0] = CATEGORIES[w];
            catV.setText("Category: " + cat[0] + "  ▾");
        }).show());
        for (View v : new View[]{name, birth, aff, catV}) f.addView(v);
        Ui.dialog(this, "Edit profile").setView(f).setPositiveButton("Save", (d, w) -> {
            if (name.getText().toString().trim().isEmpty()) return;
            String b = birth.getText().toString().trim();
            if (!b.isEmpty() && Dates.parse(b) == null) {
                Ui.toast(this, "Birth date must be yyyy-mm-dd.");
                return;
            }
            Prefs.setStr(this, "name", name.getText().toString().trim());
            Prefs.setStr(this, "birth", b);
            Prefs.setStr(this, "affiliation", aff.getText().toString().trim());
            Prefs.setStr(this, "category", cat[0]);
            db.audit("account.profile", "updated");
            refresh();
        }).setNegativeButton("Cancel", null).show();
    }

    private void importAny() {
        Docs.open(this, (data, name) -> {
            try {
                Ui.info(this, "Imported", Packages.importSigned(this, data));
                refresh();
            } catch (Exception e) {
                db.audit("package.reject", name + ": " + e.getMessage());
                Ui.info(this, "Rejected", e.getMessage() + "\n\nNothing was changed.");
            }
        });
    }

    // ------------------------------------------------------------------ license

    private ImageView qrView(String text, int dp) {
        android.graphics.Bitmap bmp = org.hyf.farming.core.Qr.bitmap(text, 4);
        android.graphics.drawable.BitmapDrawable d = new android.graphics.drawable.BitmapDrawable(getResources(), bmp);
        d.setFilterBitmap(false); // keep modules crisp when scaled
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(d);
        iv.setContentDescription("QR code of the installation ID");
        iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, dp), Ui.dp(this, dp)));
        return iv;
    }

    private void license(LinearLayout c) {
        LinearLayout id = Ui.section(c, "🆔", "Installation ID", "Copy", v -> Ui.copy(this, "Installation ID", Prefs.installationId(this)));
        TextView big = Ui.text(this, Prefs.installationId(this), 26, Ui.pal.primaryDark, true);
        big.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        id.addView(big);
        id.addView(Ui.muted(this, "Give this ID to the institute to receive a license (.hyflicense file or QR code). Licenses only work on this installation."));
        // LIC-02: the same ID as a scannable QR code (generated offline)
        String qrText = "HYF-ID:" + Prefs.installationId(this);
        try {
            ImageView qr = qrView(qrText, 160);
            qr.setOnClickListener(v -> {
                LinearLayout box = Ui.vbox(this);
                box.setGravity(Gravity.CENTER);
                box.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
                box.addView(qrView(qrText, 260));
                TextView t = Ui.text(this, Prefs.installationId(this), 16, Ui.pal.primaryDark, true);
                t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                t.setGravity(Gravity.CENTER);
                box.addView(t);
                Ui.dialog(this, "🔳 Installation ID").setView(box).setPositiveButton("Close", null).show();
            });
            LinearLayout qrRow = Ui.hbox(this);
            qrRow.setGravity(Gravity.CENTER_VERTICAL);
            qrRow.addView(qr);
            qrRow.addView(Ui.space(this, 12, 1));
            qrRow.addView(Ui.muted(this, "Let the institute scan this code instead of typing the ID. Tap it to enlarge."), Ui.weight(1));
            id.addView(qrRow);
        } catch (RuntimeException e) {
            id.addView(Ui.muted(this, "QR code unavailable: " + e.getMessage()));
        }

        LinearLayout ent = Ui.section(c, "👑", "Subscription & License", "Import license", v -> importAny());
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < Licensing.FEATURES.length; i++) {
            boolean on = Licensing.entitled(this, Licensing.FEATURES[i]);
            String until = Licensing.validUntil(this, Licensing.FEATURES[i]);
            rows.add(new String[]{Licensing.FEATURE_NAMES[i], on ? "✅ Licensed" : until != null ? "⚠ Expired / not yet valid" : "— Not licensed",
                    until == null ? "-" : until});
        }
        ent.addView(Ui.table(this, new String[]{"Feature", "Status", "Valid until"}, rows, new float[]{1.4f, 1.4f, 1f}, null));
        ent.addView(Ui.muted(this, "Licensed features use six-month or annual entitlements. All other functions are available after registration, "
                + "subject to publication rights. Verification is local, using the institute's public key."));
        ent.addView(Ui.muted(this, "Limitation: offline expiry checks cannot be guaranteed on a compromised device. The app detects clock rollback and pauses licensed features."));

        LinearLayout hist = Ui.section(c, "📜", "Imported licenses", null, null);
        List<Row> ls = db.rows("SELECT * FROM licenses ORDER BY imported DESC");
        if (ls.isEmpty()) hist.addView(Ui.muted(this, "No licenses imported."));
        for (Row r : ls)
            hist.addView(Ui.listRow(this, "📜", "Serial " + r.s("serial"), r.s("entitlements") + "\n" + r.s("valid_from") + " → " + r.s("valid_until")
                    + " · imported " + r.s("imported"), null, null));
    }

    // ------------------------------------------------------------------ security

    private void security(LinearLayout c) {
        LinearLayout s = Ui.section(c, "🛡️", "Security & Access", null, null);
        if (!Prefs.registered(this)) {
            s.addView(Ui.muted(this, "Register first (Profile tab)."));
            return;
        }
        s.addView(Ui.kv(this, "Password", "•••••••• (PBKDF2-SHA256, salted)"));
        s.addView(Ui.kv(this, "Session", signedIn ? "Signed in" : "Signed out"));
        s.addView(Ui.buttonRow(this,
                Ui.outline(this, "Change password", v -> changePassword()),
                signedIn ? Ui.outline(this, "Sign out", v -> { signedIn = false; refresh(); })
                        : Ui.button(this, "Sign in", Ui.pal.primary, v -> signIn(this::refresh))));
        s.addView(Ui.muted(this, "Two-factor authentication needs a network service and is not used in the offline edition."));

        LinearLayout p = Ui.section(c, "🔐", "Permissions", null, null);
        p.addView(Ui.body(this, "• Camera: only when you take a photo (the system camera app).\n• Location: only for GPS field surveys.\n"
                + "• Files: only the files and folders you choose.\n• Internet: not requested. The app cannot connect to the internet."));

        LinearLayout a = Ui.section(c, "📜", "Audit log (latest 40)", null, null);
        if (!signedIn) {
            a.addView(Ui.muted(this, "Sign in to view the audit log."));
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (Row r : db.rows("SELECT * FROM audit ORDER BY id DESC LIMIT 40")) rows.add(new String[]{r.s("ts"), r.s("event"), r.s("detail")});
        a.addView(Ui.table(this, new String[]{"Time", "Event", "Detail"}, rows, new float[]{1.2f, 1.1f, 1.8f}, null));
    }

    private void changePassword() {
        LinearLayout f = Ui.form(this);
        EditText old = Ui.password(this, "Current password");
        EditText p1 = Ui.password(this, "New password (min. 8)");
        EditText p2 = Ui.password(this, "Repeat new password");
        f.addView(old);
        f.addView(p1);
        f.addView(p2);
        Ui.dialog(this, "Change password").setView(f).setPositiveButton("Change", (d, w) -> {
            if (!Crypto.checkPassword(old.getText().toString(), Prefs.str(this, "pw_hash", ""))) {
                Ui.toast(this, "Current password is wrong.");
                return;
            }
            String a = p1.getText().toString();
            if (a.length() < 8 || !a.equals(p2.getText().toString())) {
                Ui.toast(this, "New passwords must match and have at least 8 characters.");
                return;
            }
            try {
                Prefs.setStr(this, "pw_hash", Crypto.hashPassword(a));
                db.audit("account.password", "changed");
                Ui.toast(this, "Password changed");
            } catch (Exception e) {
                Ui.toast(this, "Failed: " + e.getMessage());
            }
        }).setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ preferences (UI-07)

    private void preferences(LinearLayout c) {
        LinearLayout t = Ui.section(c, "🎨", "Theme", null, null);
        List<View> themes = list();
        for (int i = 0; i < Palette.ALL.length; i++) {
            final int k = i;
            Palette p = Palette.ALL[i];
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(Ui.ripple(Ui.roundStroke(p.primaryLight, Ui.dp(this, 12), Prefs.theme(this) == i ? p.primaryDark : Ui.pal.line,
                    Ui.dp(this, Prefs.theme(this) == i ? 3 : 1))));
            Ui.pad(cell, 8);
            TextView sw = new TextView(this);
            sw.setBackground(Ui.gradient(Ui.dp(this, 16), p.primaryDark, p.primary, p.accent));
            cell.addView(sw, Ui.lp(Ui.dp(this, 40), Ui.dp(this, 32)));
            TextView n = Ui.text(this, p.name, 12, Ui.pal.text, Prefs.theme(this) == i);
            n.setGravity(Gravity.CENTER);
            cell.addView(n);
            cell.setOnClickListener(v -> { Prefs.setInt(this, "theme", k); recreate(); });
            themes.add(cell);
        }
        t.addView(Ui.grid(this, themes, Ui.cols(this, 6, 3)));

        LinearLayout f = Ui.section(c, "🔤", "Font", null, null);
        List<View> fonts = list();
        for (int i = 0; i < Prefs.FONT_NAMES.length; i++) {
            final int k = i;
            fonts.add(Ui.toggle(this, Prefs.FONT_NAMES[i], Prefs.font(this) == i, v -> { Prefs.setInt(this, "font", k); recreate(); }));
        }
        f.addView(Ui.grid(this, fonts, 4));
        LinearLayout s = Ui.section(c, "🔍", "Font size", null, null);
        List<View> sizes = list();
        for (int i = 0; i < Prefs.SIZE_NAMES.length; i++) {
            final int k = i;
            sizes.add(Ui.toggle(this, Prefs.SIZE_NAMES[i], Prefs.size(this) == i, v -> { Prefs.setInt(this, "size", k); recreate(); }));
        }
        s.addView(Ui.grid(this, sizes, 3));
        s.addView(Ui.muted(this, "The system font size setting also applies."));

        LinearLayout o = Ui.section(c, "🌐", "Regional", null, null);
        o.addView(Ui.kv(this, "Language", "English (other languages need localised packages)"));
        o.addView(Ui.kv(this, "Units", "Metric (ha, kg, °C)"));
        o.addView(Ui.kv(this, "Date format", "yyyy-mm-dd / " + Dates.nice(Dates.today())));
        o.addView(Ui.kv(this, "Time format", "24-hour"));
    }

    // ------------------------------------------------------------------ help & feedback (ACC-03)

    private void help(LinearLayout c) {
        LinearLayout h = Ui.section(c, "❓", "Offline help", null, null);
        String[][] topics = {
                {"Getting started", "Register under My Account › Profile. Your installation ID is shown as four groups of four digits. Send it to the institute to get a license file, then import it under License."},
                {"Asking questions", "Question Service answers from the local knowledge base and cites its sources. For expert help, create an expert request, export it to USB or SD card, and import the signed answer file when it comes back."},
                {"Measuring", "Measurements › Image Measurement: take a photo, drag to select a region and choose a method. Leaf area needs a known width in the photo. Image methods are experimental until validated."},
                {"Sensors", "Export logger data as CSV and import it in Data Import (Sensor readings). Columns: sensor_id, ts, temperature, humidity, soil_moisture, ph, ec, light, co2, wind."},
                {"Updates", "The institute sends updates as signed package files: .hyfdata, .hyfmarket, .hyflicense and so on. Import them in Data Exchange › Packages. App updates are signed APK files."},
                {"Backups", "Data Exchange › Backup & Restore creates an encrypted .hyfbackup file. Keep it on separate storage with its password."},
        };
        for (String[] tp : topics) h.addView(Ui.listRow(this, "📘", tp[0], null, null, v -> Ui.info(this, tp[0], tp[1])));

        LinearLayout ct = Ui.section(c, "🏛️", "Institute contact", null, null);
        ct.addView(Ui.body(this, INSTITUTE_CONTACT));

        LinearLayout fb = Ui.section(c, "✍️", "Feedback", "Export", v -> exportFeedback());
        EditText in = Ui.input(this, "Tell us what works, what does not, or what you need…", null);
        in.setMinLines(3);
        fb.addView(in);
        fb.addView(Ui.button(this, "Save feedback", Ui.pal.primary, v -> {
            String t = in.getText().toString().trim();
            if (t.isEmpty()) return;
            db.exec("INSERT INTO feedback(text, created) VALUES(?,?)", t, Dates.now());
            Ui.toast(this, "Saved. Export it to send to the institute.");
            refresh();
        }));
        for (Row r : db.rows("SELECT * FROM feedback ORDER BY id DESC")) {
            fb.addView(Ui.listRow(this, "💬", r.s("text"), r.s("created") + (r.s("response").isEmpty() ? " · awaiting response"
                    : "\nResponse (" + r.s("responded") + "): " + r.s("response")), null, null));
        }
    }

    private void exportFeedback() {
        try {
            JSONObject o = new JSONObject();
            o.put("format", "hyf-feedback-1");
            o.put("installation", Prefs.installationId(this));
            o.put("exported", Dates.now());
            JSONArray arr = new JSONArray();
            for (Row r : db.rows("SELECT * FROM feedback ORDER BY id")) {
                JSONObject f = new JSONObject();
                f.put("id", r.s("id"));
                f.put("text", r.s("text"));
                f.put("created", r.s("created"));
                f.put("response", r.s("response"));
                f.put("responded", r.s("responded"));
                arr.put(f);
            }
            o.put("feedback", arr);
            if (arr.length() == 0) {
                Ui.toast(this, "No feedback to export.");
                return;
            }
            Docs.save(this, "HYF_feedback_" + Dates.today() + ".json", "application/json", o.toString(2).getBytes(StandardCharsets.UTF_8),
                    uri -> Ui.toast(this, "Feedback exported"));
        } catch (Exception e) {
            Ui.info(this, "Export failed", String.valueOf(e.getMessage()));
        }
    }
}
