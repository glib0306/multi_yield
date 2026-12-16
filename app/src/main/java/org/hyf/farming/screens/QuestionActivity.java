package org.hyf.farming.screens;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.ai.LocalAssistant;
import org.hyf.farming.core.Crypto;
import org.hyf.farming.core.Dates;
import org.hyf.farming.core.Licensing;
import org.hyf.farming.core.Prefs;
import org.hyf.farming.data.Row;
import org.hyf.farming.measure.ImageMeasure;
import org.hyf.farming.ui.BaseActivity;
import org.hyf.farming.ui.Docs;
import org.hyf.farming.ui.Photos;
import org.hyf.farming.R;
import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** AI-01..AI-03 local assistant and EXP-01..EXP-03 expert consultation via exported/imported packages. */
public class QuestionActivity extends BaseActivity {
    public static final int TAB_AI = 0, TAB_EXPERT = 1, TAB_HISTORY = 2, TAB_SAVED = 3;
    public static final int INSTITUTION_QUEUE_LIMIT = 100;

    private long convId = -1;
    private String photoPath;
    private Bitmap photo;
    private String draft = "";
    private int priority = 24;

    private static final String[][] TOPICS = {
            {"📷", "Photo Diagnosis", "Pest / Disease / Weed", "What is the disease on this rice leaf and how can I control it?"},
            {"🌱", "Crop Cultivation", "Management & Care", "What is the rice cultivation calendar from transplanting to harvest?"},
            {"🧪", "Fertilizer & Pesticide", "Use & Recommendation", "How should I split nitrogen fertilizer for rice?"},
            {"📊", "Growth Analysis", "Symptoms & Causes", "Why are older leaves pale yellow-green with poor tillering?"},
            {"⚙️", "Technology Guidance", "Methods & Equipment", "How do I calibrate a knapsack sprayer?"},
            {"📖", "General Knowledge", "Agriculture Q&A", "How should I store harvested grain?"},
    };

    @Override protected String screenTitle() { return "Question Service"; }

    @Override protected int headerImage() { return org.hyf.farming.R.drawable.img_rice_field; }
    @Override protected String screenSubtitle() { return "AI Agricultural Assistant & Expert Services"; }
    @Override protected String screenIcon() { return "💬"; }
    @Override protected String navKey() { return "question"; }
    @Override protected String[] tabs() { return new String[]{"🤖 AI Service", "🎓 Expert Service", "📋 My Questions", "🔖 Saved"}; }

    @Override
    protected void build(LinearLayout c, int tab) {
        switch (tab) {
            case TAB_EXPERT: expert(c); break;
            case TAB_HISTORY: history(c); break;
            case TAB_SAVED: saved(c); break;
            default: ai(c);
        }
    }

    // ------------------------------------------------------------------ AI tab

    private void ai(LinearLayout c) {
        licenseBanner(c, "question", "Question Service");
        // AI-01 statistics
        List<View> stats = list();
        stats.add(Ui.stat(this, "❓", Ui.fmt(db.num("SELECT COUNT(*) FROM messages WHERE role='user'")), "Questions asked", Ui.BLUE));
        stats.add(Ui.stat(this, "🤖", Ui.fmt(db.num("SELECT COUNT(*) FROM messages WHERE role='ai'")), "AI answers", Ui.pal.primary));
        stats.add(Ui.stat(this, "⏳", Ui.fmt(db.num("SELECT COUNT(*) FROM conversations WHERE mode='expert' AND status!='answered'")), "Expert pending", Ui.ORANGE));
        stats.add(Ui.stat(this, "🎓", Ui.fmt(db.num("SELECT COUNT(*) FROM conversations WHERE mode='expert' AND status='answered'")), "Expert answered", Ui.PURPLE));
        c.addView(Ui.grid(this, stats, Ui.cols(this, 4, 2)));

        LinearLayout pair = Ui.wide(this) ? Ui.hbox(this) : Ui.vbox(this);
        pair.setGravity(Gravity.TOP);
        LinearLayout hello = Ui.card(this);
        hello.setBackground(Img.coverH(this, R.drawable.img_robot, 14, 0x10000000, 0xB30F4C81, 0xF20F4C81));
        hello.setClipToOutline(true);
        LinearLayout hr = Ui.hbox(this);
        hr.addView(Ui.space(this, Ui.wide(this) ? 120 : 96, 1));
        hr.addView(Ui.space(this, 10, 1));
        LinearLayout ht = Ui.vbox(this);
        ht.addView(Ui.text(this, "Hello!", 20, Ui.GOLD, true));
        ht.addView(Ui.text(this, "I answer agricultural questions from the local knowledge base and cite my sources. "
                + "If the evidence is not enough, I will say so instead of guessing.", 13, Color.WHITE, false));
        hr.addView(ht, Ui.weight(1));
        hello.addView(hr);
        hello.addView(Ui.space(this, 1, 6));
        hello.addView(Ui.text(this, "Engine: " + LocalAssistant.ENGINE, 11, 0xDDFFFFFF, false));
        hello.addView(Ui.text(this, capability(), 11, 0xDDFFFFFF, false));
        LinearLayout topics = Ui.vbox(this);
        List<View> tl = list();
        int[] colors = {Ui.BLUE, Ui.pal.primary, Ui.PURPLE, Ui.ORANGE, Ui.TEAL, Ui.RED};
        for (int i = 0; i < TOPICS.length; i++) {
            String[] t = TOPICS[i];
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(Ui.ripple(Ui.roundStroke(Ui.light(colors[i]), Ui.dp(this, 12), Ui.mix(colors[i], Color.WHITE, 0.6f), 1)));
            Ui.pad(cell, 8);
            cell.addView(Ui.icon(this, t[0], 24));
            TextView a = Ui.text(this, t[1], 13, Ui.pal.text, true);
            a.setGravity(Gravity.CENTER);
            cell.addView(a);
            TextView b = Ui.muted(this, "(" + t[2] + ")");
            b.setGravity(Gravity.CENTER);
            cell.addView(b);
            cell.setOnClickListener(v -> {
                draft = t[3];
                if (t[1].startsWith("Photo")) Ui.toast(this, "Attach a photo with the camera button, then send.");
                refresh();
            });
            tl.add(cell);
        }
        topics.addView(Ui.grid(this, tl, 3));
        if (Ui.wide(this)) {
            pair.addView(hello, Ui.weight(1));
            pair.addView(topics, Ui.weight(1.4f));
        } else {
            pair.addView(hello);
            pair.addView(topics);
        }
        c.addView(pair);

        // conversation
        LinearLayout conv = Ui.section(c, "💬", convId > 0 ? "Conversation" : "New conversation",
                convId > 0 ? "New" : null, v -> {
                    convId = -1;
                    refresh();
                });
        if (convId > 0) for (Row m : db.rows("SELECT * FROM messages WHERE conv_id=? ORDER BY id", convId)) conv.addView(bubble(m));
        else conv.addView(Ui.muted(this, "Ask a question below, or choose a topic above."));
        c.addView(inputBar("Type your agricultural question here…", this::askAi));
    }

    private String capability() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        double gb = mi.totalMem / 1073741824.0;
        // AI-03: report the models actually installed from .hyfai packages and whether this device can run them.
        StringBuilder sb = new StringBuilder(String.format(Locale.US, "Device memory %.1f GB. ", gb));
        java.util.List<Row> models = db.rows("SELECT name, version, kind, runtime, min_ram_mb FROM models ORDER BY imported DESC");
        if (models.isEmpty()) {
            sb.append("No AI model package installed; answers come from the local knowledge base");
            if (gb < 4) sb.append(" (this device is below the 4 GB needed for on-device generative models)");
            sb.append('.');
        } else {
            sb.append("Installed models: ");
            for (int i = 0; i < models.size(); i++) {
                Row m = models.get(i);
                long need = m.l("min_ram_mb");
                boolean fits = need <= 0 || gb * 1024 >= need;
                if (i > 0) sb.append("; ");
                sb.append(m.s("name")).append(' ').append(m.s("version")).append(" (").append(m.s("kind"));
                sb.append(fits ? ", fits this device" : String.format(Locale.US, ", needs %.1f GB", need / 1024.0)).append(')');
            }
            sb.append(". This build answers by retrieval over the knowledge base and the models' Expert Q&A; it has no on-device inference runtime yet.");
        }
        return sb.toString();
    }

    private View inputBar(String hint, Runnable send) {
        LinearLayout box = Ui.card(this);
        if (photo != null) {
            LinearLayout att = Ui.hbox(this);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(photo);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            att.addView(iv, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64)));
            att.addView(Ui.space(this, 8, 1));
            att.addView(Ui.muted(this, "Photo attached"), Ui.weight(1));
            att.addView(Ui.outline(this, "Remove", v -> {
                photo = null;
                photoPath = null;
                refresh();
            }));
            box.addView(att);
        }
        LinearLayout row = Ui.hbox(this);
        TextView cam = Ui.iconCircle(this, "📷", Ui.pal.primaryLight, 42);
        cam.setContentDescription("Take photo");
        cam.setOnClickListener(v -> Photos.capture(this, this::attach));
        TextView gal = Ui.iconCircle(this, "🖼️", Ui.pal.primaryLight, 42);
        gal.setContentDescription("Choose photo");
        gal.setOnClickListener(v -> Photos.pick(this, this::attach));
        EditText in = Ui.input(this, hint, draft);
        in.setMaxLines(4);
        in.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { draft = s.toString(); }
        });
        TextView go = Ui.iconCircle(this, "➤", Ui.pal.primary, 44);
        go.setTextColor(Color.WHITE);
        go.setContentDescription("Send");
        go.setOnClickListener(v -> send.run());
        row.addView(cam);
        row.addView(Ui.space(this, 6, 1));
        row.addView(gal);
        row.addView(Ui.space(this, 6, 1));
        row.addView(in, Ui.weight(1));
        row.addView(Ui.space(this, 6, 1));
        row.addView(go);
        box.addView(row);
        return box;
    }

    private void attach(Bitmap b, String path) {
        photo = b;
        photoPath = path;
        refresh();
    }

    private View bubble(Row m) {
        boolean user = m.s("role").equals("user");
        LinearLayout wrap = Ui.vbox(this);
        wrap.setGravity(user ? Gravity.END : Gravity.START);
        LinearLayout b = Ui.vbox(this);
        int bg = user ? 0xFFCDEFC5 : m.s("role").equals("expert") ? 0xFFF3E5F5 : 0xFFF1F6FF;
        b.setBackground(Ui.round(bg, Ui.dp(this, 14)));
        Ui.pad(b, 10);
        String who = user ? "You" : m.s("role").equals("expert") ? "🎓 Expert Answer (signed)" : "🤖 AI Answer";
        b.addView(Ui.text(this, who + "  ·  " + m.s("created"), 11, Ui.pal.muted, true));
        if (!m.s("image").isEmpty() && new File(m.s("image")).exists()) {
            ImageView iv = new ImageView(this);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            iv.setImageBitmap(BitmapFactory.decodeFile(m.s("image"), o));
            iv.setAdjustViewBounds(true);
            iv.setMaxHeight(Ui.dp(this, 160));
            b.addView(iv, Ui.lp(Ui.dp(this, 160), android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView t = Ui.body(this, m.s("text"));
        t.setTextIsSelectable(true);
        b.addView(t);
        if (!user) {
            LinearLayout act = Ui.hbox(this);
            act.setPadding(0, Ui.dp(this, 6), 0, 0);
            boolean saved = m.b("saved");
            act.addView(Ui.outline(this, saved ? "🔖 Saved" : "🔖 Save", v -> {
                db.exec("UPDATE messages SET saved=? WHERE id=?", saved ? 0 : 1, m.s("id"));
                refresh();
            }));
            act.addView(Ui.space(this, 6, 1));
            act.addView(Ui.outline(this, "📋 Copy", v -> Ui.copy(this, "answer", m.s("text"))));
            if (!m.s("citations").isEmpty()) {
                act.addView(Ui.space(this, 6, 1));
                act.addView(Ui.outline(this, "📄 Sources", v -> sources(m.s("citations"))));
            }
            b.addView(act);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(user ? Ui.dp(this, 40) : 0, Ui.dp(this, 4), user ? 0 : Ui.dp(this, 24), Ui.dp(this, 4));
        wrap.addView(b, p);
        return wrap;
    }

    private void sources(String ids) {
        String[] parts = ids.split(",");
        String[] titles = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Row r = db.row("SELECT title FROM articles WHERE id=?", parts[i]);
            titles[i] = "[" + (i + 1) + "] " + (r == null ? "(removed)" : r.s("title"));
        }
        Ui.dialog(this, "Sources").setItems(titles, (d, w) -> ArticleActivity.open(this, Long.parseLong(parts[w])))
                .setPositiveButton("Close", null).show();
    }

    private long newConversation(String mode, String title) {
        db.exec("INSERT INTO conversations(mode, title, status, priority, created) VALUES(?,?,?,?,?)",
                mode, title.length() > 80 ? title.substring(0, 80) : title, mode.equals("ai") ? "open" : "draft", priority, Dates.now());
        return (long) db.num("SELECT MAX(id) FROM conversations");
    }

    private void addMessage(long conv, String role, String text, String image, String citations) {
        db.exec("INSERT INTO messages(conv_id, role, text, image, citations, created) VALUES(?,?,?,?,?,?)",
                conv, role, text, image == null ? "" : image, citations == null ? "" : citations, Dates.now());
    }

    private void askAi() {
        String q = draft.trim();
        if (q.isEmpty()) {
            Ui.toast(this, photo != null ? "Describe the crop and what you see, then send." : "Type a question first.");
            return;
        }
        String prev = null;
        if (convId > 0) {
            Row p = db.row("SELECT text FROM messages WHERE conv_id=? AND role='user' ORDER BY id DESC LIMIT 1", convId);
            if (p != null) prev = p.s("text");
        } else convId = newConversation("ai", q);
        String note = null;
        if (photo != null) {
            ImageMeasure.ColorResult cr = ImageMeasure.colors(photo, new android.graphics.Rect(0, 0, photo.getWidth(), photo.getHeight()));
            note = String.format(Locale.US, "Photo colour screen (experimental): vegetation %.0f%% of image; of plant tissue, %.0f%% brown/necrotic and %.0f%% yellowish. "
                    + "Image diagnosis is not available in this build, so the answer below is based on your text.", cr.coverPct, cr.lesionPct, cr.chlorosisPct);
        }
        addMessage(convId, "user", q, photoPath, null);
        LocalAssistant.Answer a = LocalAssistant.answer(db, q, prev, note);
        addMessage(convId, "ai", a.text, null, a.citationIds());
        db.audit("ai.ask", "conv " + convId + (a.confident ? "" : " (insufficient evidence)"));
        draft = "";
        photo = null;
        photoPath = null;
        refresh();
    }

    // ------------------------------------------------------------------ Expert tab

    private void expert(LinearLayout c) {
        boolean lic = licenseBanner(c, "question", "Expert Service");
        LinearLayout info = Ui.section(c, "🎓", "How expert consultation works offline", null, null);
        info.addView(Ui.body(this, "1. Write your question and choose a priority.\n"
                + "2. Export the request. It is encrypted so only the institute can read it. Hand it over by USB, SD card or isolated LAN.\n"
                + "3. The institute validates credits and the expert, then answers.\n"
                + "4. Import the signed .hyfanswer file. The reply appears in your conversation."));
        info.addView(Ui.muted(this, "Priority targets (1 h / 4 h / 24 h) start at institutional receipt. They are not guaranteed delivery times. "
                + "The institutional queue admits at most " + INSTITUTION_QUEUE_LIMIT + " unanswered requests. Requests remain pending until the institution confirms them."));

        LinearLayout form = Ui.section(c, "✍️", "New expert request", null, null);
        List<View> pr = list();
        for (int h : new int[]{1, 4, 24})
            pr.add(Ui.toggle(this, h + " h priority", priority == h, v -> {
                priority = h;
                refresh();
            }));
        form.addView(Ui.strip(this, pr));
        form.addView(Ui.muted(this, "Balance: " + Ui.money(db.balance()) + " (provisional). Fees are validated by the institution."));
        c.addView(inputBar("Describe the problem: crop, stage, symptoms, field…", () -> {
            String q = draft.trim();
            if (q.isEmpty()) {
                Ui.toast(this, "Describe the problem first.");
                return;
            }
            long id = newConversation("expert", q);
            addMessage(id, "user", q, photoPath, null);
            db.exec("UPDATE conversations SET package_id=? WHERE id=?", UUID.randomUUID().toString(), id);
            db.audit("expert.create", "conv " + id + " priority " + priority + "h");
            draft = "";
            photo = null;
            photoPath = null;
            Ui.toast(this, "Request saved as draft. Export it to send.");
            refresh();
        }));

        LinearLayout list = Ui.section(c, "📨", "My expert requests", "Import answer", v -> importAnswer());
        List<Row> rows = db.rows("SELECT * FROM conversations WHERE mode='expert' ORDER BY id DESC");
        if (rows.isEmpty()) list.addView(Ui.muted(this, "No expert requests yet."));
        for (Row r : rows) {
            LinearLayout item = Ui.vbox(this);
            String status = r.s("status");
            int col = status.equals("answered") ? Ui.pal.primary : status.equals("exported") ? Ui.BLUE : Ui.ORANGE;
            LinearLayout head = Ui.hbox(this);
            head.addView(Ui.text(this, r.s("title"), 14, Ui.pal.text, true), Ui.weight(1));
            head.addView(Ui.chip(this, statusLabel(status), col, Color.WHITE));
            item.addView(head);
            item.addView(Ui.muted(this, "Priority " + r.s("priority") + " h · created " + r.s("created") + " · package " + r.s("package_id").substring(0, 8)));
            LinearLayout act = Ui.hbox(this);
            act.addView(Ui.outline(this, "Open", v -> {
                convId = r.l("id");
                showConversation(r);
            }));
            if (!status.equals("answered")) {
                act.addView(Ui.space(this, 6, 1));
                act.addView(Ui.button(this, "Export request", Ui.pal.primary, v -> {
                    if (!lic) {
                        Ui.info(this, "License required", "Exporting expert requests requires an active Question Service license.");
                        return;
                    }
                    exportRequest(r);
                }));
            }
            item.addView(act);
            item.addView(Ui.divider(this));
            list.addView(item);
        }
    }

    private static String statusLabel(String s) {
        switch (s) {
            case "draft": return "Draft";
            case "exported": return "Pending institution";
            case "answered": return "Answered";
            default: return s;
        }
    }

    private void showConversation(Row conv) {
        LinearLayout box = Ui.form(this);
        for (Row m : db.rows("SELECT * FROM messages WHERE conv_id=? ORDER BY id", conv.s("id"))) box.addView(bubble(m));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        Ui.dialog(this, conv.s("title")).setView(sv).setPositiveButton("Close", (d, w) -> refresh()).show();
    }

    private void exportRequest(Row conv) {
        Ui.dialog(this, "Export expert request?")
                .setMessage("The request contains your question, installation ID" + (hasPhoto(conv) ? ", and a photo" : "")
                        + ". It will be encrypted for the institution and written to a file you choose. Nothing is sent over a network.")
                .setPositiveButton("Export", (d, w) -> {
                    try {
                        JSONObject p = new JSONObject();
                        p.put("format", "hyf-query-1");
                        p.put("package_id", conv.s("package_id"));
                        p.put("installation", Prefs.installationId(this));
                        p.put("name", Prefs.str(this, "name", ""));
                        p.put("priority_hours", conv.i("priority"));
                        p.put("created", conv.s("created"));
                        JSONArray msgs = new JSONArray();
                        for (Row m : db.rows("SELECT * FROM messages WHERE conv_id=? ORDER BY id", conv.s("id"))) {
                            JSONObject o = new JSONObject();
                            o.put("role", m.s("role"));
                            o.put("text", m.s("text"));
                            o.put("created", m.s("created"));
                            if (!m.s("image").isEmpty() && new File(m.s("image")).exists())
                                o.put("photo_jpeg_b64", Crypto.b64(jpeg(m.s("image"))));
                            msgs.put(o);
                        }
                        p.put("messages", msgs);
                        String sealed = Crypto.seal(this, "query", p.toString().getBytes(StandardCharsets.UTF_8));
                        Docs.save(this, "request_" + conv.s("package_id").substring(0, 8) + ".hyfquery", "application/octet-stream",
                                sealed.getBytes(StandardCharsets.UTF_8), uri -> {
                                    db.exec("UPDATE conversations SET status='exported' WHERE id=?", conv.s("id"));
                                    db.audit("expert.export", conv.s("package_id"));
                                    Ui.toast(this, "Request exported (encrypted).");
                                    refresh();
                                });
                    } catch (Exception e) {
                        Ui.info(this, "Export failed", String.valueOf(e.getMessage()));
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private boolean hasPhoto(Row conv) {
        return db.scalar("SELECT 1 FROM messages WHERE conv_id=? AND image!=''", conv.s("id")) != null;
    }

    private static byte[] jpeg(String path) {
        Bitmap b = Photos.decodeFile(new File(path), 1024);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (b != null) b.compress(Bitmap.CompressFormat.JPEG, 80, out);
        return out.toByteArray();
    }

    private void importAnswer() {
        Docs.open(this, (data, name) -> {
            try {
                Crypto.Verified v = Crypto.verifyEnvelope(this, new String(data, StandardCharsets.UTF_8), "answer");
                String pkg = v.payload.getString("package_id");
                Row conv = db.row("SELECT * FROM conversations WHERE package_id=?", pkg);
                if (conv == null) throw new Exception("No request with package " + pkg + " exists on this device.");
                if (db.scalar("SELECT 1 FROM messages WHERE conv_id=? AND role='expert' AND text=?", conv.s("id"), v.payload.getString("answer")) != null)
                    throw new Exception("This answer has already been imported.");
                addMessage(conv.l("id"), "expert", v.payload.getString("answer") + "\n\n— " + v.payload.optString("expert", "Institute expert")
                        + ", " + v.payload.optString("answered", ""), null, null);
                db.exec("UPDATE conversations SET status='answered' WHERE id=?", conv.s("id"));
                db.audit("expert.answer.import", pkg);
                Ui.info(this, "Answer imported", "Signature verified. The expert reply was added to \"" + conv.s("title") + "\".");
                refresh();
            } catch (Exception e) {
                db.audit("expert.answer.reject", String.valueOf(e.getMessage()));
                Ui.info(this, "Answer rejected", String.valueOf(e.getMessage()));
            }
        });
    }

    // ------------------------------------------------------------------ history & saved

    private void history(LinearLayout c) {
        LinearLayout card = Ui.section(c, "📋", "My Questions", null, null);
        List<Row> rows = db.rows("SELECT c.*, (SELECT COUNT(*) FROM messages m WHERE m.conv_id=c.id) n FROM conversations c ORDER BY id DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "No questions yet."));
        for (Row r : rows) {
            String mode = r.s("mode").equals("ai") ? "🤖" : "🎓";
            card.addView(Ui.listRow(this, mode, r.s("title"), r.s("created") + " · " + r.s("n") + " messages · " + statusLabel(r.s("status")), null, v -> {
                if (r.s("mode").equals("ai")) {
                    convId = r.l("id");
                    selectTab(TAB_AI);
                } else showConversation(r);
            }));
        }
    }

    private void saved(LinearLayout c) {
        LinearLayout card = Ui.section(c, "🔖", "Saved answers", null, null);
        List<Row> rows = db.rows("SELECT * FROM messages WHERE saved=1 ORDER BY id DESC");
        if (rows.isEmpty()) card.addView(Ui.muted(this, "Use Save on an answer to keep it here."));
        for (Row r : rows) card.addView(bubble(r));
    }
}
