package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import org.hyf.farming.ui.Ui;

import java.util.ArrayList;
import java.util.List;

/** Multi-series line chart. Each series may use the left or right axis and be dashed. NaN values are skipped. */
public class LineChartView extends View {
    public static final class Series {
        final String name;
        final double[] v;
        final int color;
        final boolean right, dashed;

        public Series(String name, double[] v, int color, boolean right, boolean dashed) {
            this.name = name;
            this.v = v;
            this.color = color;
            this.right = right;
            this.dashed = dashed;
        }
    }

    private final List<Series> series = new ArrayList<>();
    private final String[] xLabels;
    private final double lMin, lMax, rMin, rMax;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private int marker = -1;
    private String markerText;

    public LineChartView(Context c, String[] xLabels, double lMin, double lMax, double rMin, double rMax) {
        super(c);
        this.xLabels = xLabels;
        this.lMin = lMin;
        this.lMax = lMax;
        this.rMin = rMin;
        this.rMax = rMax;
        d = c.getResources().getDisplayMetrics().density;
        setContentDescription("Line chart");
    }

    public LineChartView add(Series s) {
        series.add(s);
        return this;
    }

    public LineChartView marker(int index, String text) {
        marker = index;
        markerText = text;
        return this;
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) (200 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        boolean hasRight = rMax > rMin;
        float left = 30 * d, right = w - (hasRight ? 32 * d : 10 * d), top = 26 * d, bottom = h - 20 * d;
        p.setTextSize(10 * d);
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i <= 4; i++) {
            float y = bottom - (bottom - top) * i / 4f;
            p.setColor(Ui.pal.line);
            p.setStrokeWidth(1);
            c.drawLine(left, y, right, y, p);
            p.setColor(Ui.pal.muted);
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Ui.fmt(lMin + (lMax - lMin) * i / 4), left - 4 * d, y + 3 * d, p);
            if (hasRight) {
                p.setTextAlign(Paint.Align.LEFT);
                c.drawText(Ui.fmt(rMin + (rMax - rMin) * i / 4), right + 4 * d, y + 3 * d, p);
            }
        }
        int n = xLabels.length;
        if (n == 0) return;
        float step = n > 1 ? (right - left) / (n - 1) : 0;
        int every = Math.max(1, n / 7);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Ui.pal.muted);
        for (int i = 0; i < n; i += every) c.drawText(xLabels[i], left + step * i, h - 5 * d, p);

        // legend
        float lx = left;
        for (Series s : series) {
            p.setColor(s.color);
            p.setStrokeWidth(2 * d);
            c.drawLine(lx, 10 * d, lx + 14 * d, 10 * d, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(Ui.pal.text);
            c.drawText(s.name, lx + 18 * d, 13 * d, p);
            lx += 26 * d + p.measureText(s.name);
        }

        for (Series s : series) {
            double mn = s.right ? rMin : lMin, mx = s.right ? rMax : lMax;
            Path path = new Path();
            boolean started = false;
            p.setColor(s.color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            p.setPathEffect(s.dashed ? new DashPathEffect(new float[]{8 * d, 6 * d}, 0) : null);
            for (int i = 0; i < s.v.length && i < n; i++) {
                if (Double.isNaN(s.v[i])) continue;
                float x = left + step * i;
                float y = (float) (bottom - (bottom - top) * (s.v[i] - mn) / (mx - mn));
                if (!started) path.moveTo(x, y);
                else path.lineTo(x, y);
                started = true;
            }
            c.drawPath(path, p);
            p.setPathEffect(null);
            p.setStyle(Paint.Style.FILL);
            if (!s.dashed && s.v.length <= 40) for (int i = 0; i < s.v.length && i < n; i++) {
                if (Double.isNaN(s.v[i])) continue;
                float x = left + step * i;
                float y = (float) (bottom - (bottom - top) * (s.v[i] - mn) / (mx - mn));
                c.drawCircle(x, y, 3 * d, p);
            }
        }
        if (marker >= 0 && marker < n && markerText != null && !series.isEmpty()) {
            Series s = series.get(0);
            double mn = s.right ? rMin : lMin, mx = s.right ? rMax : lMax;
            if (marker < s.v.length && !Double.isNaN(s.v[marker])) {
                float x = left + step * marker;
                float y = (float) (bottom - (bottom - top) * (s.v[marker] - mn) / (mx - mn));
                p.setColor(Ui.pal.primaryDark);
                c.drawCircle(x, y, 5 * d, p);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(11 * d);
                c.drawText(markerText, Math.min(Math.max(x, left + 40 * d), right - 40 * d), y - 10 * d, p);
            }
        }
    }
}
