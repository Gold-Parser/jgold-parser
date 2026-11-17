package com.goldparser.template.pebble;

/**
 * Column positioning for Pebble output, the equivalent of GOLD's {@code %Col:n%}. Pebble has no notion of the
 * column the output has reached, so the {@code col(n)} function writes a marker and the engine replaces every marker,
 * after rendering, by the spaces that bring its line to column {@code n} (none if the line is already there).
 */
final class ColumnMarkers {
    private static final char START = '\uE000';
    private static final char END = '\uE001';

    private ColumnMarkers() { }

    /** @return the marker text for column {@code column} */
    static String marker(int column) {
        return START + Integer.toString(column) + END;
    }

    /**
     * @param rendered text that may contain markers
     * @return the text with each marker replaced by padding; columns are counted from the start of the line
     */
    static String resolve(String rendered) {
        if (rendered.indexOf(START) < 0) {
            return rendered;
        }
        StringBuilder out = new StringBuilder(rendered.length());
        int column = 0;
        int i = 0;
        while (i < rendered.length()) {
            char c = rendered.charAt(i);
            if (c == START) {
                int end = rendered.indexOf(END, i);
                int target = Integer.parseInt(rendered.substring(i + 1, end));
                int pad = Math.max(0, target - column);
                out.append(" ".repeat(pad));
                column += pad;
                i = end + 1;
            } else {
                out.append(c);
                column = c == '\n' || c == '\r' ? 0 : column + 1;
                i++;
            }
        }
        return out.toString();
    }
}
