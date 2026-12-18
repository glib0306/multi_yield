package org.hyf.farming.core;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/** CSV import (DATA-01). */
public class CsvTest {

    @Test
    public void simpleRowsWithCrlfAndBom() {
        List<List<String>> r = Csv.parse("﻿sensor_id,ts,temperature\r\nS-01,2026-12-16 07:00,23.9\r\n");
        assertEquals(2, r.size());
        assertEquals(Arrays.asList("sensor_id", "ts", "temperature"), r.get(0));
        assertEquals(Arrays.asList("S-01", "2026-12-16 07:00", "23.9"), r.get(1));
    }

    @Test
    public void quotedCommasQuotesAndNewlines() {
        List<List<String>> r = Csv.parse("a,\"b,c\",\"say \"\"hi\"\"\",\"line1\nline2\"\n");
        assertEquals(1, r.size());
        assertEquals(Arrays.asList("a", "b,c", "say \"hi\"", "line1\nline2"), r.get(0));
    }

    @Test
    public void emptyCellsAndBlankLines() {
        List<List<String>> r = Csv.parse("x,,z\n\n,\nlast");
        assertEquals(3, r.size());
        assertEquals(Arrays.asList("x", "", "z"), r.get(0));
        assertEquals(Arrays.asList("", ""), r.get(1));
        assertEquals(Arrays.asList("last"), r.get(2));
    }

    @Test
    public void escapeRoundTrips() {
        String[] cells = {"plain", "with,comma", "with \"quote\"", "multi\nline", ""};
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < cells.length; i++) line.append(i > 0 ? "," : "").append(Csv.esc(cells[i]));
        assertEquals(Arrays.asList(cells), Csv.parse(line + "\r\n").get(0));
        assertEquals("", Csv.esc(null));
    }
}
