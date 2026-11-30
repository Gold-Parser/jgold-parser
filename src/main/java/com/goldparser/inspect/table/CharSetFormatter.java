package com.goldparser.inspect.table;

import com.goldparser.model.CharSet;
import java.util.List;

/** Writes character sets as {@code [a-z U+0020]}, optionally cutting long ones short. */
public final class CharSetFormatter {
    private static final int SHORT_LIMIT = 12;
    private static final CharSetFormatter FULL = new CharSetFormatter(Integer.MAX_VALUE);
    private static final CharSetFormatter SHORT = new CharSetFormatter(SHORT_LIMIT);

    private final int limit;

    private CharSetFormatter(int limit) {
        this.limit = limit;
    }

    /** @return a formatter that writes every range */
    public static CharSetFormatter full() {
        return FULL;
    }

    /** @return a formatter that writes the first ranges and counts the rest */
    public static CharSetFormatter shortened() {
        return SHORT;
    }

    /**
     * @param set a character set
     * @return its text
     */
    public String format(CharSet set) {
        List<CharSet.Range> ranges = set.ranges();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < ranges.size(); i++) {
            if (i == limit) {
                sb.append(" …(+").append(ranges.size() - limit).append(" more)");
                break;
            }
            CharSet.Range r = ranges.get(i);
            sb.append(i == 0 ? "" : " ").append(r.lo() == r.hi() ? code(r.lo()) : code(r.lo()) + "-" + code(r.hi()));
        }
        return sb.append(']').toString();
    }

    private static String code(int c) {
        if (c > ' ' && c < 127 && "[]\\-".indexOf(c) < 0) {
            return String.valueOf((char) c);
        }
        return String.format("U+%04X", c);
    }
}
