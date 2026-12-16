package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import org.hyf.farming.ui.Ui;

/** Donut chart with centred caption. */
public class DonutView extends View {
    private final double[] values;
    private final int[] colors;
    private final String center, sub;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public DonutView(Context c, double[] values, int[] colors, String center, String sub) {
        super(c);
        this.values = values;
        this.colors = colors;
        this.center = center;
        this.sub = sub;
        d = c.getResources().getDisplayMetrics().density;
        setContentDescription(center + " " + sub);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int s = (int) (130 * d);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()), sw = 16 * d;
        RectF r = new RectF(sw / 2 + 2, sw / 2 + 2, s - sw / 2 - 2, s - sw / 2 - 2);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        double total = 0;
        for (double v : values) total += v;
        float start = -90;
        if (total <= 0) {
            p.setColor(Ui.pal.line);
            c.drawArc(r, 0, 360, false, p);
        } else for (int i = 0; i < values.length; i++) {
            float sweep = (float) (360 * values[i] / total);
            p.setColor(colors[i % colors.length]);
            c.drawArc(r, start, sweep, false, p);
            start += sweep;
        }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Ui.pal.text);
        p.setFakeBoldText(true);
        p.setTextSize(24 * d);
        c.drawText(center, s / 2, s / 2 + 4 * d, p);
        p.setFakeBoldText(false);
        p.setTextSize(11 * d);
        p.setColor(Ui.pal.muted);
        c.drawText(sub, s / 2, s / 2 + 20 * d, p);
    }
}
