package com.smartkrishi.price;

import java.util.ArrayList;
import java.util.List;

/**
 * A small CSV reader (comma separated, "quoted, values" allowed), written by hand so the
 * project needs no extra library. It also removes the invisible BOM that Excel adds
 * to the start of "CSV UTF-8" files.
 */
public final class PriceCsvParser {

    /** The columns every upload must have, in this order. */
    public static final List<String> HEADER = List.of(
            "price_date", "market_code", "crop_code", "variety", "min_price", "max_price", "modal_price",
            "arrival_quintal");

    private PriceCsvParser() {
    }

    /** One CSV line, with its line number in the file (header = 1). */
    public record Line(int number, List<String> cells) {
    }

    public static List<Line> parse(String text) {
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        List<Line> lines = new ArrayList<>();
        String[] raw = text.split("\r\n|\n|\r", -1);
        for (int i = 0; i < raw.length; i++) {
            if (raw[i].isBlank()) {
                continue; // skip empty lines (Excel often adds one at the end)
            }
            lines.add(new Line(i + 1, splitLine(raw[i])));
        }
        return lines;
    }

    static List<String> splitLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"'); // "" inside quotes means one "
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                cells.add(cell.toString().trim());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString().trim());
        return cells;
    }
}
