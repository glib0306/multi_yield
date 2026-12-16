package org.hyf.farming.measure;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MEAS-02 / MEAS-03 image measurements from RGB photos. All methods are EXPERIMENTAL until validated against
 * reference instruments (see "Scientific validation" in the SRS). RGB indices are never labelled NDVI (MEAS-05).
 */
public final class ImageMeasure {
    private ImageMeasure() {}

    public static final String METHOD_VERSION = "HYF-ColorIdx 0.1";

    public static final class ColorResult {
        public int pixels, plantPixels;
        public double meanR, meanG, meanB;
        public double greenness;     // g / (r + g + b) of plant pixels
        public double exg;           // excess green 2g - r - b (chromatic coordinates)
        public double vari;          // (G - R) / (G + R - B)
        public double dgci;          // dark green colour index 0..1
        public double chlorosisPct;  // yellowish share of vegetation pixels
        public double lesionPct;     // brown / necrotic share of vegetation pixels
        public double coverPct;      // vegetation share of region
    }

    /** Samples the region on a grid of at most ~250 x 250 points. */
    public static ColorResult colors(Bitmap b, Rect r) {
        ColorResult out = new ColorResult();
        int step = Math.max(1, Math.max(r.width(), r.height()) / 250);
        double sr = 0, sg = 0, sb = 0;
        int chl = 0, les = 0, veg = 0;
        float[] hsv = new float[3];
        for (int y = r.top; y < r.bottom; y += step) {
            for (int x = r.left; x < r.right; x += step) {
                int c = b.getPixel(x, y);
                int R = Color.red(c), G = Color.green(c), B = Color.blue(c);
                out.pixels++;
                Color.RGBToHSV(R, G, B, hsv);
                double sum = R + G + B + 1e-9;
                double exg = 2 * G / sum - R / sum - B / sum;
                boolean green = exg > 0.05 && hsv[1] > 0.15;
                boolean yellow = hsv[0] >= 40 && hsv[0] < 70 && hsv[1] > 0.3 && hsv[2] > 0.35;
                boolean brown = hsv[0] >= 8 && hsv[0] < 40 && hsv[1] > 0.3 && hsv[2] > 0.15 && hsv[2] < 0.8;
                if (green || yellow || brown) {
                    veg++;
                    if (yellow) chl++;
                    if (brown) les++;
                }
                if (green) {
                    out.plantPixels++;
                    sr += R;
                    sg += G;
                    sb += B;
                }
            }
        }
        if (out.plantPixels > 0) {
            out.meanR = sr / out.plantPixels;
            out.meanG = sg / out.plantPixels;
            out.meanB = sb / out.plantPixels;
            double sum = out.meanR + out.meanG + out.meanB;
            out.greenness = out.meanG / sum;
            out.exg = (2 * out.meanG - out.meanR - out.meanB) / sum;
            double den = out.meanG + out.meanR - out.meanB;
            out.vari = Math.abs(den) < 1e-6 ? 0 : (out.meanG - out.meanR) / den;
            Color.RGBToHSV((int) out.meanR, (int) out.meanG, (int) out.meanB, hsv);
            out.dgci = ((hsv[0] - 60) / 60.0 + (1 - hsv[1]) + (1 - hsv[2])) / 3.0;
        }
        out.coverPct = out.pixels == 0 ? 0 : 100.0 * out.plantPixels / out.pixels;
        out.chlorosisPct = veg == 0 ? 0 : 100.0 * chl / veg;
        out.lesionPct = veg == 0 ? 0 : 100.0 * les / veg;
        return out;
    }

    /**
     * Leaf area: vegetation pixel share times the real region area. The user supplies the real width of the selected
     * region in cm (e.g. from a ruler or reference card in the photo). Returns NaN for invalid calibration.
     */
    public static double leafAreaCm2(ColorResult c, Rect r, double regionWidthCm) {
        if (!(regionWidthCm > 0) || r.width() <= 0) return Double.NaN;
        double heightCm = regionWidthCm * r.height() / r.width();
        return c.coverPct / 100.0 * regionWidthCm * heightCm;
    }

    public static final class GrainResult {
        public int blobs, estimate, threshold;
        public double medianSize;
    }

    /** Grain counting by Otsu threshold and connected components; touching grains are split by median blob size. */
    public static GrainResult grains(Bitmap b, Rect r) {
        int maxSide = 400;
        int step = Math.max(1, Math.max(r.width(), r.height()) / maxSide);
        int w = r.width() / step, h = r.height() / step;
        int[] gray = new int[w * h];
        int[] hist = new int[256];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = b.getPixel(r.left + x * step, r.top + y * step);
                int g = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100;
                gray[y * w + x] = g;
                hist[g]++;
            }
        int t = otsu(hist, w * h);
        // grains are assumed to contrast with the background; pick the minority class as foreground
        int above = 0;
        for (int v : gray) if (v > t) above++;
        boolean fgBright = above < gray.length / 2;
        boolean[] fg = new boolean[w * h];
        for (int i = 0; i < gray.length; i++) fg[i] = fgBright ? gray[i] > t : gray[i] <= t;

        boolean[] seen = new boolean[w * h];
        List<Integer> sizes = new ArrayList<>();
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < fg.length; i++) {
            if (!fg[i] || seen[i]) continue;
            int size = 0;
            q.add(i);
            seen[i] = true;
            while (!q.isEmpty()) {
                int p = q.poll();
                size++;
                int x = p % w, y = p / w;
                if (x > 0 && fg[p - 1] && !seen[p - 1]) { seen[p - 1] = true; q.add(p - 1); }
                if (x < w - 1 && fg[p + 1] && !seen[p + 1]) { seen[p + 1] = true; q.add(p + 1); }
                if (y > 0 && fg[p - w] && !seen[p - w]) { seen[p - w] = true; q.add(p - w); }
                if (y < h - 1 && fg[p + w] && !seen[p + w]) { seen[p + w] = true; q.add(p + w); }
            }
            if (size >= 6) sizes.add(size);
        }
        GrainResult g = new GrainResult();
        g.threshold = t;
        g.blobs = sizes.size();
        if (sizes.isEmpty()) return g;
        List<Integer> sorted = new ArrayList<>(sizes);
        Collections.sort(sorted);
        g.medianSize = sorted.get(sorted.size() / 2);
        int est = 0;
        for (int s : sizes) {
            if (s < g.medianSize * 0.3) continue; // debris
            est += Math.max(1, (int) Math.round(s / g.medianSize));
        }
        g.estimate = est;
        return g;
    }

    private static int otsu(int[] hist, int total) {
        double sum = 0;
        for (int i = 0; i < 256; i++) sum += i * hist[i];
        double sumB = 0, best = -1;
        int wB = 0, t = 127;
        for (int i = 0; i < 256; i++) {
            wB += hist[i];
            if (wB == 0) continue;
            int wF = total - wB;
            if (wF == 0) break;
            sumB += i * hist[i];
            double mB = sumB / wB, mF = (sum - sumB) / wF;
            double between = (double) wB * wF * (mB - mF) * (mB - mF);
            if (between > best) {
                best = between;
                t = i;
            }
        }
        return t;
    }

    /** Planar polygon area in m^2 from lat/lon points (local equirectangular projection), MEAS-04. */
    public static double polygonAreaM2(double[] lat, double[] lon) {
        int n = lat.length;
        if (n < 3) return 0;
        double lat0 = 0;
        for (double v : lat) lat0 += v;
        lat0 = Math.toRadians(lat0 / n);
        double R = 6371008.8;
        double area = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double xi = Math.toRadians(lon[i]) * R * Math.cos(lat0), yi = Math.toRadians(lat[i]) * R;
            double xj = Math.toRadians(lon[j]) * R * Math.cos(lat0), yj = Math.toRadians(lat[j]) * R;
            area += xi * yj - xj * yi;
        }
        return Math.abs(area) / 2;
    }
}
