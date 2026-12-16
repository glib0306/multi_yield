package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import org.hyf.farming.ui.Ui;

/** Vertical bar chart with value labels. The last bar is drawn darker. */
public class BarChartView extends View {
    private final String[] labels;
    private final double[] values;
    private final int color;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public BarChartView(Context c, String[] labels, double[] values, int color) {
        super(c);
        this.labels = labels;
        this.values = values;
        this.color = color;
        this.d = c.getResources().getDisplayMetrics().density;
        setMinimumHeight((int) (170 * d));
        setContentDescription("Bar chart");
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) (170 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float left = 34 * d, bottom = h - 22 * d, top = 18 * d;
        double max = 0;
        for (double v : values) max = Math.max(max, v);
        max = Math.max(1, Math.ceil(max / 10.0) * 10);
        p.setTextSize(10 * d);
        p.setColor(Ui.pal.muted);
        p.setStrokeWidth(1);
        for (int i = 0; i <= 4; i++) {
            float y = bottom - (bottom - top) * i / 4f;
            p.setColor(Ui.pal.line);
            c.drawLine(left, y, w, y, p);
            p.setColor(Ui.pal.muted);
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Ui.fmt(max * i / 4), left - 4 * d, y + 3 * d, p);
        }
        int n = values.length;
        if (n == 0) return;
        float slot = (w - left) / n;
        for (int i = 0; i < n; i++) {
            float bh = (float) ((bottom - top) * values[i] / max);
            float x0 = left + slot * i + slot * 0.2f, x1 = left + slot * (i + 1) - slot * 0.2f;
            p.setColor(i == n - 1 ? color : Ui.mix(color, 0xFFFFFFFF, 0.35f));
            c.drawRoundRect(new RectF(x0, bottom - bh, x1, bottom), 4 * d, 4 * d, p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Ui.pal.text);
            p.setTextSize(11 * d);
            c.drawText(Ui.fmt(values[i]), (x0 + x1) / 2, bottom - bh - 4 * d, p);
            p.setColor(Ui.pal.muted);
            p.setTextSize(10 * d);
            c.drawText(labels[i], (x0 + x1) / 2, h - 6 * d, p);
        }
    }
}
