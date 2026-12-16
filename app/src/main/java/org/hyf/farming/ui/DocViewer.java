package org.hyf.farming.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * KB-04 offline document viewing. PDFs are rendered page by page with the platform PdfRenderer;
 * text and Markdown files are shown as text. Nothing is opened in another app or online.
 */
public final class DocViewer {
    private DocViewer() {}

    public static void open(Activity a, File f, String title) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".pdf")) pdf(a, f, title);
        else text(a, f, title);
    }

    private static LinearLayout frame(Activity a, Dialog d, String title) {
        LinearLayout root = Ui.vbox(a);
        root.setBackgroundColor(Ui.pal.bg);
        LinearLayout bar = Ui.hbox(a);
        bar.setBackgroundColor(Ui.pal.primaryDark);
        bar.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8));
        TextView back = Ui.icon(a, "←", 22);
        back.setTextColor(Color.WHITE);
        back.setContentDescription("Close document");
        back.setOnClickListener(v -> d.dismiss());
        bar.addView(back, new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44)));
        TextView t = Ui.text(a, title, 16, Color.WHITE, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(t, Ui.weight(1));
        root.addView(bar);
        return root;
    }

    private static void text(Activity a, File f, String title) {
        Dialog d = new Dialog(a, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        LinearLayout root = frame(a, d, title);
        ScrollView sv = new ScrollView(a);
        TextView body;
        try {
            body = Ui.body(a, new String(org.hyf.farming.core.Crypto.readAll(new java.io.FileInputStream(f)), StandardCharsets.UTF_8));
        } catch (Exception e) {
            body = Ui.body(a, "Cannot read " + f.getName() + ": " + e.getMessage());
        }
        body.setTextIsSelectable(true);
        body.setLineSpacing(0, 1.2f);
        Ui.pad(body, 16);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        d.setContentView(root);
        d.show();
    }

    private static void pdf(Activity a, File f, String title) {
        final PdfRenderer renderer;
        final ParcelFileDescriptor fd;
        try {
            fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
        } catch (Exception e) {
            Ui.info(a, "Cannot open document", f.getName() + ": " + e.getMessage());
            return;
        }
        Dialog d = new Dialog(a, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        LinearLayout root = frame(a, d, title);
        ScrollView sv = new ScrollView(a);
        ImageView page = new ImageView(a);
        page.setAdjustViewBounds(true);
        page.setBackgroundColor(Color.WHITE);
        sv.addView(page);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout nav = Ui.hbox(a);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6));
        TextView label = Ui.text(a, "", 14, Ui.pal.text, true);
        label.setGravity(Gravity.CENTER);
        final int[] cur = {0};
        final int count = renderer.getPageCount();
        Runnable show = () -> {
            PdfRenderer.Page p = renderer.openPage(cur[0]);
            int w = Math.min(2000, a.getResources().getDisplayMetrics().widthPixels * 2);
            int h = (int) ((long) w * p.getHeight() / Math.max(1, p.getWidth()));
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            p.close();
            page.setImageBitmap(bmp);
            page.setContentDescription("Page " + (cur[0] + 1) + " of " + count);
            label.setText("Page " + (cur[0] + 1) + " / " + count);
            sv.scrollTo(0, 0);
        };
        TextView prev = Ui.outline(a, "‹ Previous", v -> {
            if (cur[0] > 0) {
                cur[0]--;
                show.run();
            }
        });
        TextView next = Ui.button(a, "Next ›", Ui.pal.primary, v -> {
            if (cur[0] < count - 1) {
                cur[0]++;
                show.run();
            }
        });
        nav.addView(prev, Ui.weight(1));
        nav.addView(label, Ui.weight(1));
        nav.addView(next, Ui.weight(1));
        root.addView(nav);
        d.setContentView(root);
        d.setOnDismissListener(x -> {
            try {
                renderer.close();
                fd.close();
            } catch (Exception ignored) {
            }
        });
        if (count == 0) {
            Ui.info(a, "Empty document", f.getName() + " has no pages.");
            return;
        }
        show.run();
        d.show();
    }
}
