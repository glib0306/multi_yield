package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Green-to-red risk gradient with a marker at level 0..1. */
public class RiskBarView extends View {
    private final float level;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public RiskBarView(Context c, double level) {
        super(c);
        this.level = (float) Math.max(0, Math.min(1, level));
        d = c.getResources().getDisplayMetrics().density;
        setContentDescription("Risk level " + Math.round(level * 100) + " percent");
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) (22 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float y = 12 * d, hh = 7 * d;
        p.setShader(new LinearGradient(0, 0, w, 0, new int[]{0xFF34A853, 0xFFFBBC04, 0xFFEA4335}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, y, w, y + hh), hh / 2, hh / 2, p);
        p.setShader(null);
        p.setColor(0xFF202124);
        float x = Math.max(6 * d, Math.min(w - 6 * d, w * level));
        Path t = new Path();
        t.moveTo(x - 6 * d, 2 * d);
        t.lineTo(x + 6 * d, 2 * d);
        t.lineTo(x, 11 * d);
        t.close();
        c.drawPath(t, p);
    }
}
