package com.smartkrishi.pricefeed;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Turns names written by data.gov.in ("Arhar (Tur/Red Gram)(Whole)", "Mysore (Bandipalya)")
 * into this app's crops and markets. Explainable on purpose: no fuzzy guessing.
 *
 *  1. the whole name, normalised (lowercase letters and digits only), is looked up;
 *  2. if not found, each part is looked up: the text before the first bracket, the text inside
 *     each bracket, and the pieces between "/" inside a bracket;
 *  3. a part is only used if all parts that match point to the SAME crop/market.
 *
 * Lookups check the admin's aliases first, then this app's own names.
 */
final class NameMatcher {

    /** Result: an id, IGNORE (admin said "not ours"), or null (unknown). */
    static final long IGNORE = -1L;

    private NameMatcher() {
    }

    static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /**
     * Market names in the feed often carry generic words: "Kolar APMC", "Mysore Market Yard",
     * "Hubli (Amaragol) APMC". Removing them gives the town name ("Kolar").
     */
    static String withoutMarketWords(String name) {
        if (name == null) {
            return "";
        }
        return name.replaceAll("(?i)\\b(apmc|a\\.p\\.m\\.c\\.?|market|mandi|yard|sub[- ]?yard|main|regulated)\\b", " ")
                .replaceAll("\\s+", " ").trim();
    }

    /** The whole name first, then its parts (see class comment). */
    static List<String> candidates(String name) {
        Set<String> out = new LinkedHashSet<>();
        out.add(normalize(name));
        String text = name == null ? "" : name;
        int bracket = text.indexOf('(');
        out.add(normalize(bracket >= 0 ? text.substring(0, bracket) : text));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(([^()]*)\\)").matcher(text);
        while (m.find()) {
            String inside = m.group(1);
            out.add(normalize(inside));
            for (String piece : inside.split("/")) {
                out.add(normalize(piece));
            }
        }
        out.remove("");
        return new ArrayList<>(out);
    }

    /**
     * @param aliases normalised external name -> id (IGNORE allowed)
     * @param own     normalised own name/part -> id
     */
    static Long match(String externalName, Map<String, Long> aliases, Map<String, Long> own) {
        List<String> cands = candidates(externalName);
        if (cands.isEmpty()) {
            return null;
        }
        String whole = cands.get(0);
        if (aliases.containsKey(whole)) {
            return aliases.get(whole);
        }
        if (own.containsKey(whole)) {
            return own.get(whole);
        }
        Long found = null;
        for (String part : cands.subList(1, cands.size())) {
            Long id = aliases.containsKey(part) ? aliases.get(part) : own.get(part);
            if (id == null || id == IGNORE) {
                continue;
            }
            if (found != null && !found.equals(id)) {
                return null; // two different crops/markets: too unsure, ask the admin
            }
            found = id;
        }
        return found;
    }
}
