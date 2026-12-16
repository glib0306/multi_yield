package org.hyf.farming.core;

import org.hyf.farming.data.Row;

import java.util.ArrayList;
import java.util.List;

/** RFC 4180 style CSV reading and writing. */
public final class Csv {
    private Csv() {}

    public static List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean q = false;
        if (text.startsWith("﻿")) text = text.substring(1);
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (q) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else q = false;
                } else cell.append(ch);
            } else if (ch == '"') q = true;
            else if (ch == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                if (!(row.size() == 1 && row.get(0).isEmpty())) rows.add(row);
                row = new ArrayList<>();
            } else cell.append(ch);
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }

    public static String esc(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    public static String write(List<Row> rows, String[] cols, boolean header) {
        StringBuilder sb = new StringBuilder();
        if (header) {
            for (int i = 0; i < cols.length; i++) sb.append(i > 0 ? "," : "").append(esc(cols[i]));
            sb.append("\r\n");
        }
        for (Row r : rows) {
            for (int i = 0; i < cols.length; i++) sb.append(i > 0 ? "," : "").append(esc(r.get(cols[i])));
            sb.append("\r\n");
        }
        return sb.toString();
    }
}
