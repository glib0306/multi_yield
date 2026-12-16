package org.hyf.farming.ui.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.hyf.farming.ui.Img;
import org.hyf.farming.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Modern swipeable hero carousel (UI-04): snapping cards with a peek of the next slide, depth scaling,
 * pill indicators that fill while a slide is shown, and auto-play that pauses while the user is touching it.
 */
public class Carousel extends LinearLayout {
    public interface OnPage { void onPage(int index); }

    private static final long DWELL_MS = 3000; // UI-04: slides advance every 3 s

    private final Pager pager;
    private final LinearLayout row;
    private final LinearLayout dots;
    private final List<View> pages = new ArrayList<>();
    private final List<FrameLayout> pills = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int heightPx, gapPx, peekPx;
    private int current = 0;
    private boolean running = false;
    private boolean userPaused = false;
    private final List<TextView> playBtns = new ArrayList<>();
    private ValueAnimator progress;
    private OnPage onPage;

    private final Runnable advance = () -> go(current + 1, true);
    private final Runnable resume = this::start;

    public Carousel(Context c, int heightDp) {
        super(c);
        setOrientation(VERTICAL);
        heightPx = Ui.dp(c, heightDp);
        gapPx = Ui.dp(c, 10);
        peekPx = Ui.dp(c, 26);
        pager = new Pager(c);
        pager.setHorizontalScrollBarEnabled(false);
        pager.setOverScrollMode(OVER_SCROLL_NEVER);
        pager.setClipToPadding(false);
        pager.setPadding(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 10));
        row = new LinearLayout(c);
        row.setOrientation(HORIZONTAL);
        pager.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, heightPx));
        addView(pager, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx + Ui.dp(c, 16)));
        dots = new LinearLayout(c);
        dots.setGravity(Gravity.CENTER);
        addView(dots, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 14)));
    }

    public void setOnPage(OnPage l) { onPage = l; }

    /** Small frosted-glass button that sits on the photo (UI-04 explicit controls). */
    private TextView control(Context c, String icon, String desc, OnClickListener l) {
        TextView b = Ui.icon(c, icon, 16);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(desc);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55FFFFFF),
                Ui.round(0x00000000, Ui.dp(c, 14)), Ui.round(Color.WHITE, Ui.dp(c, 14))));
        b.setOnClickListener(l);
        b.setLayoutParams(new LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28)));
        return b;
    }

    private View controls(Context c) {
        LinearLayout g = new LinearLayout(c);
        g.setOrientation(HORIZONTAL);
        g.setGravity(Gravity.CENTER_VERTICAL);
        g.setBackground(Ui.roundStroke(0x33000000, Ui.dp(c, 16), 0x55FFFFFF, Ui.dp(c, 1)));
        g.setPadding(Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2));
        g.addView(control(c, "⏮️", "Previous slide", v -> { go(current - 1, true); if (!userPaused) pauseFor(8000); }));
        TextView play = control(c, userPaused ? "▶" : "⏸️", userPaused ? "Play slideshow" : "Pause slideshow", v -> setPaused(!userPaused));
        playBtns.add(play);
        g.addView(play);
        g.addView(control(c, "⏭️", "Next slide", v -> { go(current + 1, true); if (!userPaused) pauseFor(8000); }));
        return g;
    }

    /** Explicit pause from the user: auto-play stays off until they press play. */
    public void setPaused(boolean p) {
        userPaused = p;
        for (TextView b : playBtns) {
            b.setText(p ? "▶" : "⏸️");
            b.setContentDescription(p ? "Play slideshow" : "Pause slideshow");
        }
        if (p) stop();
        else start();
    }

    public boolean isPaused() { return userPaused; }

    public int current() { return current; }

    /** Adds a slide. icon is an emoji key rendered as a Material icon. */
    public void addPage(int image, String icon, String tag, String title, String sub, String cta,
                        View.OnClickListener onCta, View.OnClickListener onCard) {
        Context c = getContext();
        int n = pages.size();
        FrameLayout card = new FrameLayout(c);
        card.setBackground(Img.cover(c, image, 22, 0x33000000, 0x00000000, 0x66000000, 0xF2061F10));
        card.setClipToOutline(true);
        card.setElevation(Ui.dp(c, 4));
        card.setOnClickListener(onCard);
        card.setContentDescription(title + ". " + sub);

        // top row: glass tag + counter
        LinearLayout top = Ui.hbox(c);
        top.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 14), 0);
        TextView chip = Ui.text(c, tag, 11, Color.WHITE, true);
        chip.setLetterSpacing(0.08f);
        chip.setBackground(Ui.roundStroke(0x40FFFFFF, Ui.dp(c, 12), 0x66FFFFFF, Ui.dp(c, 1)));
        chip.setPadding(Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 4));
        top.addView(chip);
        top.addView(Ui.grow(c));
        top.addView(controls(c));
        card.addView(top, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // bottom block: icon, title, subtitle, CTA
        LinearLayout bottom = Ui.vbox(c);
        bottom.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 16));
        LinearLayout head = Ui.hbox(c);
        TextView ic = Ui.icon(c, icon, 22);
        ic.setTextColor(Color.WHITE);
        ic.setBackground(Ui.roundStroke(0x33FFFFFF, Ui.dp(c, 20), 0x55FFFFFF, Ui.dp(c, 1)));
        head.addView(ic, new LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        head.addView(Ui.space(c, 10, 1));
        TextView t = Ui.text(c, title, 22, Color.WHITE, true);
        t.setShadowLayer(8, 0, 2, 0x88000000);
        t.setMaxLines(2);
        head.addView(t, Ui.weight(1));
        bottom.addView(head);
        TextView s = Ui.text(c, sub, 13, 0xE6FFFFFF, false);
        s.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 10));
        s.setMaxLines(2);
        bottom.addView(s);
        TextView go = Ui.text(c, cta + "  →", 13, 0xFF0B3D1E, true);
        go.setBackground(Ui.ripple(Ui.round(Color.WHITE, Ui.dp(c, 18))));
        go.setPadding(Ui.dp(c, 16), Ui.dp(c, 8), Ui.dp(c, 16), Ui.dp(c, 8));
        go.setElevation(Ui.dp(c, 2));
        go.setOnClickListener(onCta);
        bottom.addView(go, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(bottom, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        LayoutParams lp = new LayoutParams(Ui.dp(c, 300), heightPx);
        if (n > 0) lp.leftMargin = gapPx;
        row.addView(card, lp);
        pages.add(card);

        // indicator pill: track + fill
        FrameLayout pill = new FrameLayout(c);
        pill.setBackground(Ui.round(0x33000000 | (Ui.pal.primary & 0xFFFFFF), Ui.dp(c, 4)));
        View fill = new View(c);
        fill.setBackground(Ui.round(Ui.pal.primary, Ui.dp(c, 4)));
        fill.setPivotX(0);
        fill.setScaleX(0);
        pill.addView(fill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pill.setOnClickListener(v -> { go(n, true); pauseFor(8000); });
        pill.setContentDescription("Slide " + (n + 1));
        LayoutParams pl = new LayoutParams(Ui.dp(c, 8), Ui.dp(c, 6));
        pl.setMargins(Ui.dp(c, 3), 0, Ui.dp(c, 3), 0);
        dots.addView(pill, pl);
        pills.add(pill);
        layoutPills(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w == ow) return;
        int pw = w - pager.getPaddingLeft() - pager.getPaddingRight() - (pages.size() > 1 ? peekPx + gapPx : 0);
        boolean wide = w > Ui.dp(getContext(), 700);
        if (wide && pages.size() > 1) pw = (w - pager.getPaddingLeft() - pager.getPaddingRight() - gapPx - peekPx) * 2 / 3;
        final int pageW = pw;
        post(() -> {
            for (View p : pages) {
                ViewGroup.LayoutParams lp = p.getLayoutParams();
                lp.width = pageW;
                p.setLayoutParams(lp);
            }
            // trailing space so the last card can snap to the left edge
            row.setPadding(0, 0, Math.max(0, pager.getWidth() - pager.getPaddingLeft() - pager.getPaddingRight() - pageW), 0);
            pager.post(() -> {
                pager.scrollTo(offsetOf(current), 0);
                depth();
            });
        });
    }

    private int offsetOf(int i) {
        if (i <= 0 || pages.isEmpty()) return 0;
        return pages.get(i).getLeft();
    }

    /** Scroll to slide i (wrapping) and restart its timer. */
    public void go(int i, boolean animate) {
        if (pages.isEmpty()) return;
        int n = pages.size();
        current = ((i % n) + n) % n;
        if (animate) pager.smoothScrollTo(offsetOf(current), 0);
        else pager.scrollTo(offsetOf(current), 0);
        layoutPills(true);
        if (onPage != null) onPage.onPage(current);
        if (running) schedule();
    }

    private void layoutPills(boolean animate) {
        for (int k = 0; k < pills.size(); k++) {
            FrameLayout p = pills.get(k);
            View fill = p.getChildAt(0);
            int target = Ui.dp(getContext(), k == current ? 28 : 8);
            ViewGroup.LayoutParams lp = p.getLayoutParams();
            if (animate && lp.width != target) {
                ValueAnimator a = ValueAnimator.ofInt(lp.width, target);
                a.setDuration(260);
                a.setInterpolator(new DecelerateInterpolator());
                a.addUpdateListener(v -> {
                    lp.width = (int) v.getAnimatedValue();
                    p.setLayoutParams(lp);
                });
                a.start();
            } else {
                lp.width = target;
                p.setLayoutParams(lp);
            }
            if (k != current) fill.setScaleX(0);
        }
    }

    /** True while at least half of the carousel is on screen; auto-play idles otherwise. */
    private boolean onScreen() {
        android.graphics.Rect r = new android.graphics.Rect();
        return isShown() && getGlobalVisibleRect(r) && r.height() * 2 >= getHeight();
    }

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (onScreen()) schedule();
            else handler.postDelayed(this, 1000);
        }
    };

    private void schedule() {
        handler.removeCallbacks(advance);
        handler.removeCallbacks(watch);
        if (!onScreen() && isAttachedToWindow()) {
            if (progress != null) progress.cancel();
            handler.postDelayed(watch, 1000);
            return;
        }
        if (progress != null) progress.cancel();
        if (pills.isEmpty()) return;
        View fill = pills.get(current).getChildAt(0);
        progress = ValueAnimator.ofFloat(0f, 1f);
        progress.setDuration(DWELL_MS);
        progress.setInterpolator(new LinearInterpolator());
        progress.addUpdateListener(v -> fill.setScaleX((float) v.getAnimatedValue()));
        progress.start();
        handler.postDelayed(() -> {
            if (onScreen()) advance.run();
            else { if (progress != null) progress.cancel(); handler.postDelayed(watch, 1000); }
        }, DWELL_MS);
    }

    public void start() {
        if (userPaused) return;
        running = true;
        handler.removeCallbacks(resume);
        schedule();
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(advance);
        handler.removeCallbacks(resume);
        handler.removeCallbacks(watch);
        handler.removeCallbacksAndMessages(null);
        if (progress != null) progress.cancel();
        for (FrameLayout p : pills) p.getChildAt(0).setScaleX(0);
    }

    /** Stops auto-play and resumes it after a quiet period. */
    public void pauseFor(long ms) {
        boolean was = running;
        stop();
        if (was || ms > 0) handler.postDelayed(resume, ms);
    }

    /** Cards away from the centre shrink and fade slightly, giving the strip depth. */
    private void depth() {
        int sx = pager.getScrollX();
        for (View p : pages) {
            if (p.getWidth() == 0) continue;
            float f = Math.min(1f, Math.abs(p.getLeft() - sx) / (float) p.getWidth());
            float sc = 1f - 0.07f * f;
            p.setScaleY(sc);
            p.setScaleX(1f - 0.03f * f);
            p.setAlpha(1f - 0.25f * f);
        }
    }

    private final class Pager extends HorizontalScrollView {
        private float downX;

        Pager(Context c) { super(c); }

        @Override
        public void fling(int velocityX) {
            // snapping is handled on touch up
        }

        @Override
        protected void onScrollChanged(int l, int t, int ol, int ot) {
            super.onScrollChanged(l, t, ol, ot);
            depth();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                pauseFor(10000);
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            return super.onInterceptTouchEvent(e);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    pauseFor(10000);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean r = super.onTouchEvent(e);
                    float dx = e.getX() - downX;
                    int threshold = pages.isEmpty() ? 0 : pages.get(0).getWidth() / 6;
                    int target = current;
                    if (dx < -threshold && current < pages.size() - 1) target = current + 1;
                    else if (dx > threshold && current > 0) target = current - 1;
                    go(target, true);
                    return r;
                }
            }
            return super.onTouchEvent(e);
        }
    }
}
