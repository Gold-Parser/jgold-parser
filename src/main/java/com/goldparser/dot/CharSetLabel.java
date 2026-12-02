package com.goldparser.dot;

import com.goldparser.model.CharSet;
import java.util.ArrayList;
import java.util.List;

/** Short, readable text for a character set: {@code a-z, 0-9, _}. */
public final class CharSetLabel {
    private static final int MAX_RANGES = 6;

    private CharSetLabel() { }

    /**
     * @param set the characters
     * @return their ranges, printable characters as themselves and others as {@code \}{@code uXXXX}; long sets are
     *         cut short with {@code …} and their size
     */
    public static String of(CharSet set) {
        List<String> parts = new ArrayList<>();
        List<CharSet.Range> ranges = set.ranges();
        for (int i = 0; i < Math.min(ranges.size(), MAX_RANGES); i++) {
            CharSet.Range r = ranges.get(i);
            parts.add(r.lo() == r.hi() ? show(r.lo())
                    : r.hi() == r.lo() + 1 ? show(r.lo()) + ", " + show(r.hi()) : show(r.lo()) + "-" + show(r.hi()));
        }
        if (ranges.size() > MAX_RANGES) {
            parts.add("… (" + set.size() + " chars)");
        }
        return String.join(", ", parts);
    }

    private static String show(int c) {
        if (c == ' ') {
            return "' '";
        }
        if (c > ' ' && c < 0x7F) {
            return String.valueOf((char) c);
        }
        return switch (c) {
            case '\t' -> "\\t";
            case '\n' -> "\\n";
            case '\r' -> "\\r";
            default -> String.format("\\u%04X", c);
        };
    }
}
