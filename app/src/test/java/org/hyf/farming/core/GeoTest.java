package org.hyf.farming.core;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** GIS-01 geometry helpers. */
public class GeoTest {

    /** A square of side metres with its south-west corner at (lat, lon). */
    private static List<double[]> square(double lat, double lon, double side) {
        double dLat = side / 111_195.0;                        // metres per degree of latitude (mean Earth radius)
        double dLon = dLat / Math.cos(Math.toRadians(lat));
        return Arrays.asList(new double[]{lat, lon}, new double[]{lat, lon + dLon},
                new double[]{lat + dLat, lon + dLon}, new double[]{lat + dLat, lon});
    }

    @Test
    public void areaOfOneHectare() {
        assertEquals(10_000, Geo.areaM2(square(10.5, 105.2, 100)), 50);   // tropics
        assertEquals(10_000, Geo.areaM2(square(52.0, 5.0, 100)), 50);     // mid latitude
        assertEquals(40_000, Geo.areaM2(square(-20.0, -45.0, 200)), 200); // southern hemisphere
    }

    @Test
    public void tooFewPointsHaveNoArea() {
        assertEquals(0, Geo.areaM2(Arrays.asList(new double[]{1, 1}, new double[]{2, 2})), 0);
    }

    @Test
    public void geoStringRoundTrip() {
        List<double[]> ring = square(10.123456, 105.654321, 80);
        List<double[]> back = Geo.parseGeo(Geo.ringToGeo(ring));
        assertEquals(ring.size(), back.size());
        for (int i = 0; i < ring.size(); i++) {
            assertEquals(ring.get(i)[0], back.get(i)[0], 1e-7);
            assertEquals(ring.get(i)[1], back.get(i)[1], 1e-7);
        }
        assertTrue(Geo.parseGeo("").isEmpty());
        assertTrue(Geo.parseGeo(null).isEmpty());
    }

    @Test
    public void frameAroundContainsAllPointsAndNormalises() {
        List<double[]> pts = square(10.0, 105.0, 500);
        Geo.Frame f = Geo.around(pts, 0.1);
        assertTrue(f.valid());
        for (double[] p : pts) {
            assertTrue(f.contains(p[0], p[1]));
            assertTrue(f.x(p[1]) > 0 && f.x(p[1]) < 1);
            assertTrue(f.y(p[0]) > 0 && f.y(p[0]) < 1);
        }
        assertEquals(0f, f.x(f.west), 1e-6);
        assertEquals(1f, f.x(f.east), 1e-6);
        assertEquals(0f, f.y(f.north), 1e-6);
        assertFalse(f.contains(f.north + 0.01, f.east));
    }

    @Test
    public void invalidFrames() {
        assertFalse(new Geo.Frame(10, 11, 5, 4).valid());  // north below south
        assertFalse(new Geo.Frame(91, 0, 5, 4).valid());   // beyond the pole
        assertTrue(new Geo.Frame(11, 10, 5, 4).valid());
    }

    @Test
    public void slippyTileCorners() {
        assertEquals(-180, Geo.tileLon(0, 0), 1e-9);
        assertEquals(0, Geo.tileLon(1, 1), 1e-9);
        assertEquals(85.0511287798, Geo.tileLat(0, 0), 1e-6); // Web Mercator limit
        assertEquals(0, Geo.tileLat(1, 1), 1e-9);
    }
}
