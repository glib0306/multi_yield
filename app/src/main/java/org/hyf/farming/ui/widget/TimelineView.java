package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import org.hyf.farming.ui.Ui;

/** Growth-stage timeline: done stages checked, current stage highlighted. */
public class TimelineView extends View {
    private final String[] names, subs;
    private final int current;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public TimelineView(Context c, String[] names, String[] subs, int current) {
        super(c);
        this.names = names;
        this.subs = subs;
        this.current = current;
        d = c.getResources().getDisplayMetrics().density;
        setContentDescription("Current stage " + (current >= 0 && current < names.length ? names[current] : ""));
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) (78 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        int n = names.length;
        float w = getWidth(), slot = w / n, cy = 20 * d;
        p.setStrokeWidth(3 * d);
        for (int i = 0; i < n - 1; i++) {
            p.setColor(i < current ? Ui.pal.primary : Ui.pal.line);
            c.drawLine(slot * (i + 0.5f), cy, slot * (i + 1.5f), cy, p);
        }
        for (int i = 0; i < n; i++) {
            float cx = slot * (i + 0.5f);
            boolean done = i < current, now = i == current;
            p.setStyle(Paint.Style.FILL);
            p.setColor(now ? Ui.pal.primary : done ? Ui.pal.primaryLight : 0xFFEDEFEE);
            c.drawCircle(cx, cy, (now ? 15 : 12) * d, p);
            p.setColor(now ? 0xFFFFFFFF : done ? Ui.pal.primary : Ui.GREY);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(12 * d);
            p.setFakeBoldText(true);
            c.drawText(done ? "✓" : String.valueOf(i + 1), cx, cy + 4 * d, p);
            p.setTextSize(11 * d);
            p.setFakeBoldText(now);
            p.setColor(now ? Ui.pal.primaryDark : Ui.pal.text);
            c.drawText(names[i], cx, 52 * d, p);
            p.setFakeBoldText(false);
            p.setColor(Ui.pal.muted);
            p.setTextSize(10 * d);
            if (subs != null) c.drawText(subs[i], cx, 66 * d, p);
        }
    }
}
