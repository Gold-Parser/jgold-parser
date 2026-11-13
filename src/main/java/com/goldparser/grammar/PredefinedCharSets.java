package com.goldparser.grammar;

import com.goldparser.model.CharSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** The GOLD pre-defined character sets ({Letter}, {Digit}, {Printable}, ...). Names are case-insensitive. */
public final class PredefinedCharSets {
    private static final Map<String, CharSet> SETS = new HashMap<>();

    static {
        put("HT", CharSet.ofChar(0x09));
        put("LF", CharSet.ofChar(0x0A));
        put("VT", CharSet.ofChar(0x0B));
        put("FF", CharSet.ofChar(0x0C));
        put("CR", CharSet.ofChar(0x0D));
        put("Space", CharSet.ofChar(0x20));
        put("NBSP", CharSet.ofChar(0xA0));
        put("LS", CharSet.ofChar(0x2028));
        put("PS", CharSet.ofChar(0x2029));
        put("Number", CharSet.range('0', '9'));
        put("Digit", CharSet.range('0', '9'));
        put("Letter", CharSet.ofRanges('A', 'Z', 'a', 'z'));
        put("AlphaNumeric", CharSet.ofRanges('0', '9', 'A', 'Z', 'a', 'z'));
        put("Printable", CharSet.ofRanges(0x20, 0x7E, 0xA0, 0xA0));
        put("Letter Extended", CharSet.ofRanges(0xC0, 0xD6, 0xD8, 0xF6, 0xF8, 0xFF));
        put("Printable Extended", CharSet.range(0xA1, 0xFF));
        put("Whitespace", CharSet.ofRanges(0x09, 0x0D, 0x20, 0x20, 0xA0, 0xA0));
        put("All Latin", CharSet.ofRanges('A', 'Z', 'a', 'z', 0xAA, 0xAA, 0xB5, 0xB5, 0xBA, 0xBA, 0xC0, 0xD6,
                0xD8, 0xF6, 0xF8, 0x24F, 0x1E00, 0x1EFF, 0x2C60, 0x2C7F, 0xA720, 0xA7FF));
        put("All Printable", CharSet.ofRanges(0x20, 0x7F, 0xA0, 0x200A, 0x2010, 0x2027, 0x202F, 0x205F,
                0x2065, 0x2069, 0x2070, 0xD7FF, 0xE000, 0xFEFE, 0xFF00, 0xFFEF));
        put("All Space", CharSet.ofRanges(0x20, 0x20, 0xA0, 0xA0, 0x1680, 0x1680, 0x180E, 0x180E,
                0x2000, 0x200A, 0x202F, 0x202F, 0x205F, 0x205F, 0x3000, 0x3000));
        put("All Newline", CharSet.ofRanges(0x0A, 0x0A, 0x0D, 0x0D, 0x2028, 0x2029));
        put("All Whitespace", CharSet.ofRanges(0x09, 0x0D, 0x20, 0x20, 0x85, 0x85, 0xA0, 0xA0, 0x1680, 0x1680,
                0x180E, 0x180E, 0x2000, 0x200A, 0x2028, 0x2029, 0x202F, 0x202F, 0x205F, 0x205F, 0x3000, 0x3000));
        SETS.put("all letters", lettersOfBmp());
    }

    private PredefinedCharSets() {
    }

    private static void put(String name, CharSet set) {
        SETS.put(name.toLowerCase(Locale.ROOT), set);
    }

    private static CharSet lettersOfBmp() {
        java.util.List<CharSet.Range> ranges = new java.util.ArrayList<>();
        int start = -1;
        for (int c = 0; c <= CharSet.MAX_CHAR + 1; c++) {
            boolean in = c <= CharSet.MAX_CHAR && !(c >= 0xD800 && c <= 0xDFFF) && Character.isLetter(c);
            if (in && start < 0) {
                start = c;
            } else if (!in && start >= 0) {
                ranges.add(new CharSet.Range(start, c - 1));
                start = -1;
            }
        }
        return new CharSet(ranges);
    }

    /**
     * @param name set name, case-insensitive, without braces
     * @return the predefined set, if one exists
     */
    public static Optional<CharSet> find(String name) {
        return Optional.ofNullable(SETS.get(name.trim().toLowerCase(Locale.ROOT)));
    }
}
