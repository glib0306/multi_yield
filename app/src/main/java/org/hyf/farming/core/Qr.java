package org.hyf.farming.core;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.nio.charset.StandardCharsets;

/**
 * Minimal QR Code encoder and clean-image decoder (ISO/IEC 18004): byte mode, error-correction levels L and M,
 * versions 1-40. Used offline for LIC-02: the installation ID is shown as a QR code, and a license issued as a QR
 * image file (BMP/PNG from the institute's generator) can be imported. The decoder reads computer-generated,
 * axis-aligned images only (not camera photos) and rejects any image whose error-correction codewords disagree.
 * Algorithm after Project Nayuki's reference implementation (MIT).
 */
public final class Qr {
    private Qr() {}

    public static final int L = 0, M = 1;
    private static final int MAX_VERSION = 40;
    // [level][version]
    private static final int[][] ECC_PER_BLOCK = {
            {-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30},
            {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28}};
    private static final int[][] NUM_BLOCKS = {
            {-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25},
            {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49}};
    private static final int[] FORMAT_BITS = {1, 0}; // L, M

    /** Encodes text at level M. */
    public static boolean[][] encode(String text) { return encode(text, M); }

    /** Encodes text into a square module matrix (true = dark), without the quiet zone. */
    public static boolean[][] encode(String text, int ecl) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        int ver = 0;
        for (int v = 1; v <= MAX_VERSION; v++) {
            int ccBits = v <= 9 ? 8 : 16;
            if (4 + ccBits + data.length * 8 <= dataCodewords(v, ecl) * 8) {
                ver = v;
                break;
            }
        }
        if (ver == 0) throw new IllegalArgumentException("Text too long for QR code (" + data.length + " bytes)");

        // bit stream
        int cap = dataCodewords(ver, ecl) * 8;
        BitBuf bb = new BitBuf(cap);
        bb.append(4, 4);
        bb.append(data.length, ver <= 9 ? 8 : 16);
        for (byte b : data) bb.append(b & 0xFF, 8);
        bb.append(0, Math.min(4, cap - bb.len));
        bb.append(0, (8 - bb.len % 8) % 8);
        for (int pad = 0xEC; bb.len < cap; pad ^= 0xEC ^ 0x11) bb.append(pad, 8);
        byte[] codewords = new byte[cap / 8];
        for (int i = 0; i < bb.len; i++) if (bb.bits[i]) codewords[i >>> 3] |= 1 << (7 - (i & 7));

        Matrix m = new Matrix(ver, ecl);
        m.drawFunctionPatterns();
        m.drawCodewords(addEcc(codewords, ver, ecl));
        int best = 0;
        long minPenalty = Long.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            m.applyMask(mask);
            m.drawFormatBits(mask);
            long p = m.penalty();
            if (p < minPenalty) {
                best = mask;
                minPenalty = p;
            }
            m.applyMask(mask); // undo (XOR)
        }
        m.applyMask(best);
        m.drawFormatBits(best);
        return m.modules;
    }

    // ANDROID-BEGIN (removed when this file is reused by the desktop license tool, see tools/licenseqr)
    /** Decodes a QR image file's bitmap (see {@link #decodePixels}). */
    public static String decode(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        if ((long) w * h > 16_000_000L) throw new IllegalArgumentException("Image is too large.");
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        return decodePixels(px, w, h);
    }

    /** Renders text as a QR bitmap with a 4-module quiet zone, each module {@code scale} px. */
    public static Bitmap bitmap(String text, int scale) {
        boolean[][] q = encode(text);
        int n = q.length, border = 4, size = (n + border * 2) * scale;
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                int my = y / scale - border, mx = x / scale - border;
                boolean dark = my >= 0 && my < n && mx >= 0 && mx < n && q[my][mx];
                px[y * size + x] = dark ? Color.BLACK : Color.WHITE;
            }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.RGB_565);
    }
    // ANDROID-END

    // ------------------------------------------------------------------ decoding of clean QR image files

    /** Decodes a QR image given as ARGB pixels (computer-generated, axis-aligned, with a light quiet zone). */
    public static String decodePixels(int[] argb, int w, int h) {
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (dark(argb[y * w + x])) {
                    if (x < x0) x0 = x;
                    if (x > x1) x1 = x;
                    if (y < y0) y0 = y;
                    if (y > y1) y1 = y;
                }
        if (x1 < 0) throw new IllegalArgumentException("No QR code found in the image.");
        int run = 0;
        while (x0 + run <= x1 && dark(argb[y0 * w + x0 + run])) run++;
        double modEst = run / 7.0;
        if (modEst < 1) throw new IllegalArgumentException("QR code is too small or not a QR code.");
        int ver = (int) Math.round(((x1 - x0 + 1) / modEst - 17) / 4.0);
        if (ver < 1 || ver > MAX_VERSION) throw new IllegalArgumentException("Not a QR code (no finder pattern).");
        int size = ver * 4 + 17;
        double mx = (x1 - x0 + 1) / (double) size, my = (y1 - y0 + 1) / (double) size;
        if (Math.abs(mx - my) > 0.2 * mx) throw new IllegalArgumentException("Image is not square; use the original file, not a photo.");
        boolean[][] g = new boolean[size][size];
        for (int r = 0; r < size; r++)
            for (int c = 0; c < size; c++) {
                int px = Math.min(w - 1, (int) (x0 + (c + 0.5) * mx)), py = Math.min(h - 1, (int) (y0 + (r + 0.5) * my));
                g[r][c] = dark(argb[py * w + px]);
            }
        return decode(g);
    }

    private static boolean dark(int argb) {
        int a = argb >>> 24;
        if (a < 128) return false;
        int r = (argb >> 16) & 0xFF, gr = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return r * 299 + gr * 587 + b * 114 < 128_000;
    }

    /** Decodes a module matrix (true = dark, no quiet zone). Byte mode, levels L and M. */
    public static String decode(boolean[][] g) {
        int size = g.length, ver = (size - 17) / 4;
        if (ver < 1 || ver > MAX_VERSION || ver * 4 + 17 != size) throw new IllegalArgumentException("Bad QR size " + size);
        int[] fmt = readFormat(g, true);
        if (fmt == null) fmt = readFormat(g, false);
        if (fmt == null) throw new IllegalArgumentException("QR format information is unreadable.");
        int ecl = fmt[0] == 1 ? L : fmt[0] == 0 ? M : -1;
        if (ecl < 0) throw new IllegalArgumentException("Unsupported QR error-correction level (use L or M).");
        Matrix m = new Matrix(ver, ecl);
        m.drawFunctionPatterns();
        for (int y = 0; y < size; y++) System.arraycopy(g[y], 0, m.modules[y], 0, size);
        m.applyMask(fmt[1]);
        // read codewords in placement order
        byte[] raw = new byte[rawModules(ver) / 8];
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++)
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!m.function[y][x] && i < raw.length * 8) {
                        if (m.modules[y][x]) raw[i >>> 3] |= 1 << (7 - (i & 7));
                        i++;
                    }
                }
        }
        // de-interleave and check every block's error-correction codewords
        int numBlocks = NUM_BLOCKS[ecl][ver], eccLen = ECC_PER_BLOCK[ecl][ver];
        int numShort = numBlocks - raw.length % numBlocks, shortLen = raw.length / numBlocks;
        byte[][] blocks = new byte[numBlocks][shortLen + 1];
        int k = 0;
        for (int a = 0; a < shortLen + 1; a++)
            for (int b = 0; b < numBlocks; b++)
                if (a != shortLen - eccLen || b >= numShort) blocks[b][a] = raw[k++];
        byte[] div = rsDivisor(eccLen);
        java.io.ByteArrayOutputStream data = new java.io.ByteArrayOutputStream();
        for (int b = 0; b < numBlocks; b++) {
            int datLen = shortLen - eccLen + (b < numShort ? 0 : 1);
            byte[] dat = java.util.Arrays.copyOf(blocks[b], datLen);
            byte[] ecc = java.util.Arrays.copyOfRange(blocks[b], shortLen + 1 - eccLen, shortLen + 1);
            if (!java.util.Arrays.equals(rsRemainder(dat, div), ecc))
                throw new IllegalArgumentException("QR code is damaged or was altered (error-correction check failed).");
            data.write(dat, 0, dat.length);
        }
        byte[] d = data.toByteArray();
        int pos = 0;
        int mode = bits(d, pos, 4);
        pos += 4;
        if (mode != 4) throw new IllegalArgumentException("Unsupported QR content mode " + mode + " (byte mode expected).");
        int cc = ver <= 9 ? 8 : 16;
        int len = bits(d, pos, cc);
        pos += cc;
        if (pos + len * 8 > d.length * 8) throw new IllegalArgumentException("QR length field is invalid.");
        byte[] out = new byte[len];
        for (int n = 0; n < len; n++, pos += 8) out[n] = (byte) bits(d, pos, 8);
        return new String(out, StandardCharsets.UTF_8);
    }

    private static int bits(byte[] d, int pos, int n) {
        int v = 0;
        for (int i = 0; i < n; i++) {
            int p = pos + i;
            v = (v << 1) | (p < d.length * 8 ? (d[p >>> 3] >>> (7 - (p & 7))) & 1 : 0);
        }
        return v;
    }

    /** Reads one copy of the 15 format bits and returns {ecl format bits, mask}, or null if too many errors. */
    private static int[] readFormat(boolean[][] g, boolean first) {
        int size = g.length, bits = 0;
        for (int i = 0; i < 15; i++) {
            int x, y;
            if (first) {
                if (i <= 5) { x = 8; y = i; }
                else if (i == 6) { x = 8; y = 7; }
                else if (i == 7) { x = 8; y = 8; }
                else if (i == 8) { x = 7; y = 8; }
                else { x = 14 - i; y = 8; }
            } else {
                if (i < 8) { x = size - 1 - i; y = 8; }
                else { x = 8; y = size - 15 + i; }
            }
            if (g[y][x]) bits |= 1 << i;
        }
        int best = -1, bestDist = 4;
        for (int data = 0; data < 32; data++) {
            int rem = data;
            for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
            int enc = (data << 10 | rem) ^ 0x5412;
            int dist = Integer.bitCount(enc ^ bits);
            if (dist < bestDist) {
                bestDist = dist;
                best = data;
            }
        }
        return best < 0 ? null : new int[]{best >> 3, best & 7};
    }

    // ------------------------------------------------------------------ capacity and ECC

    private static int rawModules(int ver) {
        int r = (16 * ver + 128) * ver + 64;
        if (ver >= 2) {
            int na = ver / 7 + 2;
            r -= (25 * na - 10) * na - 55;
            if (ver >= 7) r -= 36;
        }
        return r;
    }

    private static int dataCodewords(int ver, int ecl) {
        return rawModules(ver) / 8 - ECC_PER_BLOCK[ecl][ver] * NUM_BLOCKS[ecl][ver];
    }

    private static byte[] addEcc(byte[] data, int ver, int ecl) {
        int numBlocks = NUM_BLOCKS[ecl][ver], eccLen = ECC_PER_BLOCK[ecl][ver];
        int raw = rawModules(ver) / 8;
        int numShort = numBlocks - raw % numBlocks;
        int shortLen = raw / numBlocks;
        byte[][] blocks = new byte[numBlocks][];
        byte[] div = rsDivisor(eccLen);
        for (int i = 0, k = 0; i < numBlocks; i++) {
            int datLen = shortLen - eccLen + (i < numShort ? 0 : 1);
            byte[] dat = new byte[datLen];
            System.arraycopy(data, k, dat, 0, datLen);
            k += datLen;
            byte[] ecc = rsRemainder(dat, div);
            byte[] block = new byte[shortLen + 1];
            System.arraycopy(dat, 0, block, 0, datLen);
            // short blocks get a dummy byte at datLen that is skipped while interleaving
            System.arraycopy(ecc, 0, block, block.length - eccLen, eccLen);
            blocks[i] = block;
        }
        byte[] out = new byte[raw];
        int o = 0;
        for (int i = 0; i < shortLen + 1; i++)
            for (int j = 0; j < numBlocks; j++)
                if (i != shortLen - eccLen || j >= numShort) out[o++] = blocks[j][i];
        return out;
    }

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z & 0xFF;
    }

    private static byte[] rsDivisor(int degree) {
        byte[] r = new byte[degree];
        r[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < r.length; j++) {
                r[j] = (byte) gfMul(r[j] & 0xFF, root);
                if (j + 1 < r.length) r[j] ^= r[j + 1];
            }
            root = gfMul(root, 0x02);
        }
        return r;
    }

    private static byte[] rsRemainder(byte[] data, byte[] div) {
        byte[] r = new byte[div.length];
        for (byte b : data) {
            int factor = (b ^ r[0]) & 0xFF;
            System.arraycopy(r, 1, r, 0, r.length - 1);
            r[r.length - 1] = 0;
            for (int i = 0; i < r.length; i++) r[i] ^= gfMul(div[i] & 0xFF, factor);
        }
        return r;
    }

    private static final class BitBuf {
        final boolean[] bits;
        int len;

        BitBuf(int cap) { bits = new boolean[cap]; }

        void append(int val, int n) {
            for (int i = n - 1; i >= 0; i--) bits[len++] = ((val >>> i) & 1) != 0;
        }
    }

    // ------------------------------------------------------------------ module matrix

    private static final class Matrix {
        final int ver, size, ecl;
        final boolean[][] modules, function;

        Matrix(int ver, int ecl) {
            this.ver = ver;
            this.ecl = ecl;
            size = ver * 4 + 17;
            modules = new boolean[size][size];
            function = new boolean[size][size];
        }

        void set(int x, int y, boolean dark) {
            modules[y][x] = dark;
            function[y][x] = true;
        }

        void drawFunctionPatterns() {
            for (int i = 0; i < size; i++) {
                set(6, i, i % 2 == 0);
                set(i, 6, i % 2 == 0);
            }
            finder(3, 3);
            finder(size - 4, 3);
            finder(3, size - 4);
            int[] al = alignment();
            int n = al.length;
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++)
                    if (!(i == 0 && j == 0 || i == 0 && j == n - 1 || i == n - 1 && j == 0))
                        for (int dy = -2; dy <= 2; dy++)
                            for (int dx = -2; dx <= 2; dx++)
                                set(al[i] + dx, al[j] + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            drawFormatBits(0);
            if (ver >= 7) {
                int rem = ver;
                for (int i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
                int bits = ver << 12 | rem;
                for (int i = 0; i < 18; i++) {
                    boolean b = ((bits >>> i) & 1) != 0;
                    int a = size - 11 + i % 3, c = i / 3;
                    set(a, c, b);
                    set(c, a, b);
                }
            }
        }

        private void finder(int x, int y) {
            for (int dy = -4; dy <= 4; dy++)
                for (int dx = -4; dx <= 4; dx++) {
                    int xx = x + dx, yy = y + dy;
                    if (xx < 0 || xx >= size || yy < 0 || yy >= size) continue;
                    int d = Math.max(Math.abs(dx), Math.abs(dy));
                    set(xx, yy, d != 2 && d != 4);
                }
        }

        private int[] alignment() {
            if (ver == 1) return new int[0];
            int na = ver / 7 + 2;
            int step = (ver * 8 + na * 3 + 5) / (na * 4 - 4) * 2;
            int[] r = new int[na];
            r[0] = 6;
            for (int i = na - 1, pos = size - 7; i >= 1; i--, pos -= step) r[i] = pos;
            return r;
        }

        void drawFormatBits(int mask) {
            int data = FORMAT_BITS[ecl] << 3 | mask;
            int rem = data;
            for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
            int bits = (data << 10 | rem) ^ 0x5412;
            for (int i = 0; i <= 5; i++) set(8, i, bit(bits, i));
            set(8, 7, bit(bits, 6));
            set(8, 8, bit(bits, 7));
            set(7, 8, bit(bits, 8));
            for (int i = 9; i < 15; i++) set(14 - i, 8, bit(bits, i));
            for (int i = 0; i < 8; i++) set(size - 1 - i, 8, bit(bits, i));
            for (int i = 8; i < 15; i++) set(8, size - 15 + i, bit(bits, i));
            set(8, size - 8, true);
        }

        private static boolean bit(int x, int i) { return ((x >>> i) & 1) != 0; }

        void drawCodewords(byte[] data) {
            int i = 0;
            for (int right = size - 1; right >= 1; right -= 2) {
                if (right == 6) right = 5;
                for (int vert = 0; vert < size; vert++)
                    for (int j = 0; j < 2; j++) {
                        int x = right - j;
                        boolean upward = ((right + 1) & 2) == 0;
                        int y = upward ? size - 1 - vert : vert;
                        if (!function[y][x] && i < data.length * 8) {
                            modules[y][x] = bit(data[i >>> 3] & 0xFF, 7 - (i & 7));
                            i++;
                        }
                    }
            }
        }

        void applyMask(int mask) {
            for (int y = 0; y < size; y++)
                for (int x = 0; x < size; x++) {
                    boolean inv;
                    switch (mask) {
                        case 0: inv = (x + y) % 2 == 0; break;
                        case 1: inv = y % 2 == 0; break;
                        case 2: inv = x % 3 == 0; break;
                        case 3: inv = (x + y) % 3 == 0; break;
                        case 4: inv = (x / 3 + y / 2) % 2 == 0; break;
                        case 5: inv = x * y % 2 + x * y % 3 == 0; break;
                        case 6: inv = (x * y % 2 + x * y % 3) % 2 == 0; break;
                        default: inv = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                    }
                    if (inv && !function[y][x]) modules[y][x] = !modules[y][x];
                }
        }

        /** Simplified penalty (runs, 2x2 blocks, balance); any mask decodes, this just favours clean ones. */
        long penalty() {
            long p = 0;
            for (int a = 0; a < size; a++) {
                int runR = 1, runC = 1;
                for (int b = 1; b < size; b++) {
                    if (modules[a][b] == modules[a][b - 1]) { runR++; if (runR == 5) p += 3; else if (runR > 5) p++; } else runR = 1;
                    if (modules[b][a] == modules[b - 1][a]) { runC++; if (runC == 5) p += 3; else if (runC > 5) p++; } else runC = 1;
                }
            }
            int dark = 0;
            for (int y = 0; y < size; y++)
                for (int x = 0; x < size; x++) {
                    if (modules[y][x]) dark++;
                    if (x < size - 1 && y < size - 1) {
                        boolean c = modules[y][x];
                        if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) p += 3;
                    }
                }
            int total = size * size;
            int k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1;
            return p + Math.max(0, k) * 10L;
        }
    }
}
