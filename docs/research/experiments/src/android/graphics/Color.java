package android.graphics;
/** Desktop stand-in following Skia's SkRGBToHSV, which android.graphics.Color.RGBToHSV calls. */
public class Color {
    public static int red(int c) { return (c >> 16) & 0xFF; }
    public static int green(int c) { return (c >> 8) & 0xFF; }
    public static int blue(int c) { return c & 0xFF; }
    public static int rgb(int r, int g, int b) { return 0xFF000000 | (r << 16) | (g << 8) | b; }
    public static void RGBToHSV(int r, int g, int b, float[] hsv) {
        int min = Math.min(r, Math.min(g, b)), max = Math.max(r, Math.max(g, b)), delta = max - min;
        float v = max / 255f;
        if (delta == 0) { hsv[0] = 0; hsv[1] = 0; hsv[2] = v; return; }
        float s = (float) delta / max, h;
        if (r == max) h = (float) (g - b) / delta;
        else if (g == max) h = 2 + (float) (b - r) / delta;
        else h = 4 + (float) (r - g) / delta;
        h *= 60; if (h < 0) h += 360;
        hsv[0] = h; hsv[1] = s; hsv[2] = v;
    }
}
