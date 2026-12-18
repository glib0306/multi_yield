package android.graphics;
/** Desktop stand-in: ARGB pixel array with the getPixel contract of android.graphics.Bitmap. */
public class Bitmap {
    private final int w, h; private final int[] px;
    public Bitmap(int w, int h, int[] px) { this.w = w; this.h = h; this.px = px; }
    public int getWidth() { return w; }
    public int getHeight() { return h; }
    public int getPixel(int x, int y) { return px[y * w + x]; }
}
