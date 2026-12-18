package org.hyf.farming.core;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * QR encoder/decoder (LIC-02). Bit-exactness against a reference encoder was checked separately with the Python
 * "qrcode" library; these tests guard the round trip, capacity limits and tamper detection.
 */
public class QrTest {

    private static String randomText(Random r, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append((char) (32 + r.nextInt(95)));
        return sb.toString();
    }

    /** Renders like the license generator: scale px per module, 4-module white border. */
    private static int[] render(boolean[][] m, int scale, int[] sizeOut) {
        int n = m.length, border = 4, size = (n + 2 * border) * scale;
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                int my = y / scale - border, mx = x / scale - border;
                boolean dark = my >= 0 && my < n && mx >= 0 && mx < n && m[my][mx];
                px[y * size + x] = dark ? 0xFF000000 : 0xFFFFFFFF;
            }
        sizeOut[0] = size;
        return px;
    }

    @Test
    public void roundTripAllLevelsAndManyLengths() {
        Random r = new Random(42);
        int[] lengths = {1, 7, 17, 32, 60, 120, 250, 400, 700, 1000, 1500, 2000};
        for (int ecl : new int[]{Qr.L, Qr.M})
            for (int len : lengths) {
                String text = randomText(r, len);
                boolean[][] m = Qr.encode(text, ecl);
                assertEquals("square", m.length, m[0].length);
                assertEquals("size is 4v+17", 1, (m.length - 17) % 4 == 0 ? 1 : 0);
                assertEquals("matrix decode, ecl " + ecl + " len " + len, text, Qr.decode(m));
            }
    }

    @Test
    public void utf8TextSurvives() {
        String text = "HYF ✓ é 漢字 ★ " + "Lúa gạo";
        assertEquals(text, Qr.decode(Qr.encode(text, Qr.M)));
        assertEquals(text, Qr.decode(Qr.encode(text, Qr.L)));
    }

    @Test
    public void smallestVersionIsChosen() {
        assertEquals(21, Qr.encode("A", Qr.M).length);                         // version 1
        assertEquals(25, Qr.encode("HYF-ID:9618-3892-9666-4060", Qr.M).length); // version 2 (26 bytes)
    }

    @Test
    public void tooLongTextIsRejected() {
        String big = new String(new char[2400]).replace('\0', 'x'); // > 2331 bytes, the v40-M byte capacity
        try {
            Qr.encode(big, Qr.M);
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("too long"));
        }
    }

    @Test
    public void decodesRenderedImageAtSeveralScales() {
        String env = "{\"format\":\"hyf-signed-1\",\"type\":\"license\",\"payload\":\"{\\\"serial\\\":\\\"LIC-1\\\"}\",\"sig\":\"MEUCIQ==\"}";
        boolean[][] m = Qr.encode(env, Qr.M);
        for (int scale : new int[]{1, 2, 3, 6, 9}) {
            int[] size = new int[1];
            int[] px = render(m, scale, size);
            assertEquals("scale " + scale, env, Qr.decodePixels(px, size[0], size[0]));
        }
    }

    @Test
    public void decodesWithExtraMarginAndOffset() {
        boolean[][] m = Qr.encode("offset test 12345", Qr.L);
        int[] size = new int[1];
        int[] px = render(m, 5, size);
        int s = size[0], w = s + 37, h = s + 11;
        int[] big = new int[w * h];
        java.util.Arrays.fill(big, 0xFFFFFFFF);
        for (int y = 0; y < s; y++) System.arraycopy(px, y * s, big, (y + 5) * w + 30, s);
        assertEquals("offset test 12345", Qr.decodePixels(big, w, h));
    }

    @Test
    public void tamperedImageIsRejected() {
        boolean[][] m = Qr.encode(randomText(new Random(1), 300), Qr.M);
        int n = m.length;
        // flip a 3x3 block of data modules in the lower-right area (no function patterns there in this version)
        for (int y = n - 12; y < n - 9; y++)
            for (int x = n - 12; x < n - 9; x++) m[y][x] = !m[y][x];
        try {
            Qr.decode(m);
            fail("tampering must be detected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("damaged") || expected.getMessage().contains("invalid")
                    || expected.getMessage().contains("mode"));
        }
    }

    @Test
    public void blankImageIsRejected() {
        int[] px = new int[100 * 100];
        java.util.Arrays.fill(px, 0xFFFFFFFF);
        try {
            Qr.decodePixels(px, 100, 100);
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("No QR code"));
        }
    }

    @Test
    public void bytesAreUtf8() {
        String t = "é";
        boolean[][] m = Qr.encode(t, Qr.M);
        assertEquals(new String(t.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8), Qr.decode(m));
    }
}
