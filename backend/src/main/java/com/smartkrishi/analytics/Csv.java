package com.smartkrishi.analytics;

import java.util.List;

/**
 * Writes CSV safely.
 * 1. Quotes cells that contain commas, quotes or line breaks (RFC 4180).
 * 2. "CSV injection" guard: a cell that starts with = + - @ (or a tab / carriage return) could run as a
 *    formula when the file is opened in Excel. Such text cells get a leading apostrophe, so they show as
 *    plain text. Numbers are written by the code, not typed by users, so they are left alone.
 */
public final class Csv {

    /** Byte-order mark, so Excel opens the file as UTF-8 and Kannada names display correctly. */
    public static final String BOM = "﻿";

    private final StringBuilder out = new StringBuilder(BOM);

    public Csv row(List<?> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(cell(cells.get(i)));
        }
        out.append("\r\n");
        return this;
    }

    public Csv row(Object... cells) {
        return row(List.of(cells.length == 0 ? new Object[0] : replaceNulls(cells)));
    }

    @Override
    public String toString() {
        return out.toString();
    }

    static String cell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        String s = value.toString();
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static Object[] replaceNulls(Object[] cells) {
        Object[] copy = cells.clone();
        for (int i = 0; i < copy.length; i++) {
            if (copy[i] == null) {
                copy[i] = "";
            }
        }
        return copy;
    }
}
