package org.hyf.farming.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Agronomy models (FOR-01 / FOR-02). */
public class AgroTest {

    @Test
    public void extraterrestrialRadiationMatchesFao56Example8() {
        // FAO-56 Example 8: 20°S, 3 September (day 246) -> Ra = 32.2 MJ m-2 day-1 = 13.1 mm/day
        assertEquals(32.2 / 2.45, Agro.ra(-20, 246), 0.05);
    }

    @Test
    public void radiationIsSeasonalAndNeverNegative() {
        // northern mid-latitude: summer much higher than winter
        assertTrue(Agro.ra(50, 172) > 2 * Agro.ra(50, 355));
        // polar night: no radiation, clamped at zero
        assertEquals(0, Agro.ra(80, 355), 1e-9);
        // near the equator roughly constant through the year (about 14-16 mm/day)
        for (int doy = 1; doy <= 365; doy += 30) {
            double r = Agro.ra(1, doy);
            assertTrue("doy " + doy + " -> " + r, r > 13.5 && r < 16.5);
        }
    }

    @Test
    public void riceStagesFromDaysAfterPlanting() {
        Agro.Stages s = Agro.stages("Rice");
        assertEquals("Planting", s.names[s.index(0)]);
        assertEquals("Tillering", s.names[s.index(28)]);
        assertEquals("Panicle", s.names[s.index(45)]);
        assertEquals("Maturity", s.names[s.index(200)]);
        assertEquals(132, s.total);
    }

    @Test
    public void unknownCropUsesGenericCalendar() {
        Agro.Stages s = Agro.stages("dragonfruit");
        assertEquals(3, s.names.length);
        assertEquals(Agro.stages(null).total, s.total);
    }

    @Test
    public void completeness() {
        assertEquals(1, Agro.completeness(0, 0), 0);
        assertEquals(0.5, Agro.completeness(84, 168), 1e-9);
        assertEquals(1, Agro.completeness(200, 168), 0);
    }
}
