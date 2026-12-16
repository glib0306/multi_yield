package org.hyf.farming.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Region;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Offline schematic farm map (GIS-01). Field polygons are stored in normalised 0..1 map coordinates;
 * no map tiles are ever requested from the network.
 */
public class FieldMapView extends View {
    public static final class Shape {
        public final String id, label, sub;
        public final float[] pts;
        public final int color;

        public Shape(String id, String label, String sub, float[] pts, int color) {
            this.id = id;
            this.label = label;
            this.sub = sub;
            this.pts = pts;
            this.color = color;
        }
    }

    public static final class Pin {
        public final String label;
        public final float x, y;
        public final int color;

        public Pin(String label, float x, float y, int color) {
            this.label = label;
            this.x = x;
            this.y = y;
            this.color = color;
        }
    }

    public interface OnShape { void onShape(String id); }

    private final List<Shape> shapes = new ArrayList<>();
    private final List<Pin> pins = new ArrayList<>();
    private final List<android.graphics.Bitmap> baseImgs = new ArrayList<>();
    private final List<RectF> baseRects = new ArrayList<>();
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final int heightDp;
    private OnShape listener;
    private String selected;
    public boolean showLabels = true, showTerrain = true, showWater = true, showRoads = true;

    public FieldMapView(Context c, int heightDp) {
        super(c);
        this.heightDp = heightDp;
        d = c.getResources().getDisplayMetrics().density;
        setContentDescription("Farm map");
    }

    public void addShape(Shape s) { shapes.add(s); }
    public void addPin(Pin p) { pins.add(p); }

    /** Adds an offline base-map image placed at normalised map coordinates (GIS-01; never fetched from a network). */
    public void addBase(android.graphics.Bitmap b, RectF normalised) {
        if (b == null) return;
        baseImgs.add(b);
        baseRects.add(normalised);
        setContentDescription("Farm map with offline base map");
    }

    public boolean hasBase() { return !baseImgs.isEmpty(); }
    public void setOnShape(OnShape l) { listener = l; }
    public void select(String id) { selected = id; invalidate(); }

    /** Parses "x,y;x,y;..." into a float array. */
    public static float[] parse(String poly) {
        if (poly == null || poly.isEmpty()) return new float[0];
        String[] pts = poly.split(";");
        float[] out = new float[pts.length * 2];
        for (int i = 0; i < pts.length; i++) {
            String[] xy = pts[i].split(",");
            out[i * 2] = Float.parseFloat(xy[0].trim());
            out[i * 2 + 1] = Float.parseFloat(xy[1].trim());
        }
        return out;
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) (heightDp * d));
    }

    private Path path(Shape s, float w, float h) {
        Path path = new Path();
        for (int i = 0; i < s.pts.length; i += 2) {
            float x = s.pts[i] * w, y = s.pts[i + 1] * h;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF4E8F3A);
        c.drawRoundRect(new RectF(0, 0, w, h), 14 * d, 14 * d, p);
        boolean base = !baseImgs.isEmpty();
        if (base) {
            int save = c.save();
            Path clip = new Path();
            clip.addRoundRect(new RectF(0, 0, w, h), 14 * d, 14 * d, Path.Direction.CW);
            c.clipPath(clip);
            for (int i = 0; i < baseImgs.size(); i++) {
                RectF n = baseRects.get(i);
                c.drawBitmap(baseImgs.get(i), null, new RectF(n.left * w, n.top * h, n.right * w, n.bottom * h), bmpPaint);
            }
            c.restoreToCount(save);
        }
        if (showTerrain && !base) {
            Random r = new Random(7);
            for (int i = 0; i < 160; i++) {
                p.setColor(i % 3 == 0 ? 0xFF2F6B25 : 0xFF3C7A2E);
                c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, (4 + r.nextFloat() * 8) * d, p);
            }
        }
        if (showWater && !base) {
            p.setColor(0xFF4FA3D9);
            c.drawOval(new RectF(w * 0.46f, h * 0.80f, w * 0.62f, h * 0.95f), p);
        }
        if (showRoads && !base) {
            p.setColor(0xFFB9B4A6);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4 * d);
            Path road = new Path();
            road.moveTo(0, h * 0.53f);
            road.cubicTo(w * 0.3f, h * 0.50f, w * 0.5f, h * 0.58f, w, h * 0.70f);
            c.drawPath(road, p);
            p.setStyle(Paint.Style.FILL);
        }
        for (Shape s : shapes) {
            if (s.pts.length < 6) continue;
            Path path = path(s, w, h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(base ? (s.color & 0x00FFFFFF) | 0x8C000000 : s.color);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            boolean sel = s.id.equals(selected);
            p.setStrokeWidth((sel ? 3.5f : 1.5f) * d);
            p.setColor(sel ? 0xFFFFEB3B : 0xFFFFFFFF);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
        if (showLabels) for (Shape s : shapes) {
            if (s.pts.length < 6) continue;
            float cx = 0, cy = 0;
            int n = s.pts.length / 2;
            for (int i = 0; i < s.pts.length; i += 2) {
                cx += s.pts[i];
                cy += s.pts[i + 1];
            }
            cx = cx / n * w;
            cy = cy / n * h;
            label(c, cx, cy, s.label, s.sub);
        }
        for (Pin pin : pins) {
            float x = pin.x * w, y = pin.y * h;
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, 8 * d, p);
            p.setColor(pin.color);
            c.drawCircle(x, y, 6 * d, p);
            if (showLabels) label(c, x, y - 20 * d, pin.label, null);
        }
        p.setColor(0xFFFFFFFF);
        p.setTextSize(12 * d);
        p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText("N ↑", w - 10 * d, 18 * d, p);
        p.setFakeBoldText(false);
    }

    private void label(Canvas c, float cx, float cy, String a, String b) {
        p.setTextSize(11 * d);
        p.setFakeBoldText(true);
        float tw = p.measureText(a);
        if (b != null) {
            p.setFakeBoldText(false);
            tw = Math.max(tw, p.measureText(b));
        }
        float bh = (b != null ? 30 : 17) * d;
        RectF r = new RectF(cx - tw / 2 - 6 * d, cy - bh / 2, cx + tw / 2 + 6 * d, cy + bh / 2);
        p.setColor(0xCC0B3D1B);
        c.drawRoundRect(r, 6 * d, 6 * d, p);
        p.setColor(0xFFFFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        c.drawText(a, cx, r.top + 12 * d, p);
        p.setFakeBoldText(false);
        if (b != null) c.drawText(b, cx, r.top + 25 * d, p);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return listener != null;
        if (e.getAction() == MotionEvent.ACTION_UP && listener != null) {
            int w = getWidth(), h = getHeight();
            Region clip = new Region(0, 0, w, h);
            for (int i = shapes.size() - 1; i >= 0; i--) {
                Shape s = shapes.get(i);
                if (s.pts.length < 6) continue;
                Region r = new Region();
                r.setPath(path(s, w, h), clip);
                if (r.contains((int) e.getX(), (int) e.getY())) {
                    select(s.id);
                    listener.onShape(s.id);
                    performClick();
                    return true;
                }
            }
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
