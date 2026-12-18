package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Shows a bitmap and lets the user drag a rectangle to select the measurement region (MEAS-01). */
public class ImageRegionView extends View {
    private Bitmap bmp;
    private final RectF dst = new RectF();
    private float sx, sy, ex, ey;
    private boolean hasSel;
    private Rect reference;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float d;

    public ImageRegionView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setContentDescription("Image. Drag to select the measurement region.");
    }

    /** Shows a fixed calibration reference box (bitmap pixels) in orange. */
    public void setReference(Rect r) {
        reference = r;
        invalidate();
    }

    public Bitmap bitmap() { return bmp; }

    public void clearSelection() {
        hasSel = false;
        invalidate();
    }

    public void setBitmap(Bitmap b) {
        bmp = b;
        hasSel = false;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) (260 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        p.setColor(0xFF263238);
        c.drawRect(0, 0, getWidth(), getHeight(), p);
        if (bmp == null) {
            p.setColor(0xFFB0BEC5);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(14 * d);
            c.drawText("Capture or choose an image", getWidth() / 2f, getHeight() / 2f, p);
            return;
        }
        float s = Math.min(getWidth() / (float) bmp.getWidth(), getHeight() / (float) bmp.getHeight());
        float w = bmp.getWidth() * s, h = bmp.getHeight() * s;
        dst.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
        c.drawBitmap(bmp, null, dst, p);
        if (reference != null) {
            float k = dst.width() / bmp.getWidth();
            RectF rr = new RectF(dst.left + reference.left * k, dst.top + reference.top * k, dst.left + reference.right * k, dst.top + reference.bottom * k);
            p.setColor(0x33FF9800);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(rr, p);
            p.setColor(0xFFFF9800);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            c.drawRect(rr, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(11 * d);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText("reference", rr.left + 3 * d, rr.top - 3 * d, p);
        }
        if (hasSel) {
            RectF r = new RectF(Math.min(sx, ex), Math.min(sy, ey), Math.max(sx, ex), Math.max(sy, ey));
            p.setColor(0x33FFEB3B);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(r, p);
            p.setColor(0xFFFFEB3B);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            c.drawRect(r, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bmp == null) return false;
        // a drag that starts on the letterbox bars (outside the picture) scrolls the page instead of selecting
        if (e.getAction() == MotionEvent.ACTION_DOWN && !dst.contains(e.getX(), e.getY())) return false;
        float x = Math.max(dst.left, Math.min(dst.right, e.getX()));
        float y = Math.max(dst.top, Math.min(dst.bottom, e.getY()));
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                sx = ex = x;
                sy = ey = y;
                hasSel = true;
                break;
            case MotionEvent.ACTION_MOVE:
                ex = x;
                ey = y;
                break;
            case MotionEvent.ACTION_UP:
                ex = x;
                ey = y;
                if (Math.abs(ex - sx) < 10 * d || Math.abs(ey - sy) < 10 * d) hasSel = false;
                performClick();
                break;
        }
        invalidate();
        return true;
    }

    @Override
    public boolean performClick() { return super.performClick(); }

    /** Selected region in bitmap pixel coordinates; the whole image if nothing is selected. */
    public Rect region() {
        if (bmp == null) return new Rect();
        if (!hasSel || dst.width() <= 0) return new Rect(0, 0, bmp.getWidth(), bmp.getHeight());
        float s = bmp.getWidth() / dst.width();
        int l = (int) ((Math.min(sx, ex) - dst.left) * s), t = (int) ((Math.min(sy, ey) - dst.top) * s);
        int r = (int) ((Math.max(sx, ex) - dst.left) * s), b = (int) ((Math.max(sy, ey) - dst.top) * s);
        Rect out = new Rect(Math.max(0, l), Math.max(0, t), Math.min(bmp.getWidth(), r), Math.min(bmp.getHeight(), b));
        return out.width() < 2 || out.height() < 2 ? new Rect(0, 0, bmp.getWidth(), bmp.getHeight()) : out;
    }

    public boolean hasSelection() { return hasSel; }
}
