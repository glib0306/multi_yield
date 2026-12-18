package org.hyf.farming.core;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** HW-01 sensor line parsing (the format documented in the user guide, appendix C). */
public class SerialLinkTest {

    @Test
    public void fullLine() {
        String[] id = {"default"};
        Map<String, Double> v = SerialLink.parse("ID=S-01,T=24.5,H=61,SM=32,PH=6.4,EC=1.2,L=18000,CO2=420,RAIN=0,WIND=2.1", id);
        assertEquals("S-01", id[0]);
        assertEquals(24.5, v.get("temperature"), 1e-9);
        assertEquals(61, v.get("humidity"), 1e-9);
        assertEquals(32, v.get("soil_moisture"), 1e-9);
        assertEquals(6.4, v.get("ph"), 1e-9);
        assertEquals(1.2, v.get("ec"), 1e-9);
        assertEquals(18000, v.get("light"), 1e-9);
        assertEquals(420, v.get("co2"), 1e-9);
        assertEquals(0, v.get("rain"), 1e-9);
        assertEquals(2.1, v.get("wind"), 1e-9);
        assertEquals(9, v.size());
    }

    @Test
    public void aliasesSeparatorsAndColons() {
        String[] id = {"S-09"};
        Map<String, Double> v = SerialLink.parse("temp:20.1 rh:55;  lux=300 sensor=N7", id);
        assertEquals("N7", id[0]);
        assertEquals(20.1, v.get("temperature"), 1e-9);
        assertEquals(55, v.get("humidity"), 1e-9);
        assertEquals(300, v.get("light"), 1e-9);
    }

    @Test
    public void keysAreCaseInsensitive() {
        Map<String, Double> v = SerialLink.parse("t=1,H=2,Sm=3", null);
        assertEquals(3, v.size());
    }

    @Test
    public void defaultIdKeptWhenLineHasNone() {
        String[] id = {"S-02"};
        SerialLink.parse("T=10", id);
        assertEquals("S-02", id[0]);
    }

    @Test
    public void unsafeIdIsIgnored() {
        String[] id = {"S-02"};
        SerialLink.parse("ID=../../x,T=10", id);
        assertEquals("S-02", id[0]);
    }

    @Test
    public void garbageNumbersAndNaNAreSkipped() {
        Map<String, Double> v = SerialLink.parse("T=abc;H=50;SM=NaN;PH=Infinity", null);
        assertEquals(1, v.size());
        assertEquals(50, v.get("humidity"), 1e-9);
        assertNull(v.get("temperature"));
    }

    @Test
    public void emptyAndNullLines() {
        assertTrue(SerialLink.parse("", null).isEmpty());
        assertTrue(SerialLink.parse(null, null).isEmpty());
        assertTrue(SerialLink.parse("garbage line", null).isEmpty());
        assertFalse(SerialLink.parse("x=1,T=2", null).isEmpty());
    }
}
