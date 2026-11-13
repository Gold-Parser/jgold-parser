package com.goldparser.template.pgt;

import java.util.Locale;

/** Letter case of generated identifiers ({@code ##ID-CASE}). */
enum IdCase {
    PROPER, UPPER, LOWER, NONE;

    /**
     * @param text template value such as {@code Propercase} or {@code UPPERCASE}
     * @return the matching case
     * @throws IllegalArgumentException if the text names no case
     */
    static IdCase parse(String text) {
        switch (text.toLowerCase(Locale.ROOT)) {
            case "propercase": return PROPER;
            case "uppercase": return UPPER;
            case "lowercase": return LOWER;
            case "none": return NONE;
            default:
                throw new IllegalArgumentException("##ID-CASE must be ProperCase, Uppercase, Lowercase or None, not '"
                        + text + "'");
        }
    }
}
