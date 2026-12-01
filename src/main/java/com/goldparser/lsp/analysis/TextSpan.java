package com.goldparser.lsp.analysis;

/**
 * A range of a text by character offsets.
 *
 * @param start offset of the first character
 * @param end   offset after the last character
 */
public record TextSpan(int start, int end) {
    public TextSpan {
        if (start < 0 || end < start) {
            throw new IllegalArgumentException("Bad span " + start + ".." + end);
        }
    }

    /** @return the number of characters */
    public int length() {
        return end - start;
    }

    /** @return whether {@code offset} is inside the span, or right after its last character */
    public boolean touches(int offset) {
        return offset >= start && offset <= end;
    }

    /** @return whether {@code offset} is on one of the span's characters */
    public boolean covers(int offset) {
        return offset >= start && offset < end;
    }

    /** @return whether the two spans share at least one character, or are empty spans at the same place */
    public boolean overlaps(TextSpan other) {
        return start < other.end && other.start < end || start == other.start && end == other.end;
    }

    /** @return the text of the span */
    public String of(String text) {
        return text.substring(start, Math.min(end, text.length()));
    }
}
