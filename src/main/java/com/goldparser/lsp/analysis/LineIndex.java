package com.goldparser.lsp.analysis;

import java.util.ArrayList;
import java.util.List;

/** Converts between character offsets and LSP line / character positions. Line breaks are LF, CRLF and CR. */
public final class LineIndex {
    private final int length;
    private final List<Integer> starts = new ArrayList<>();
    private final List<Integer> ends = new ArrayList<>();

    /** @param text the text to index */
    public LineIndex(String text) {
        length = text.length();
        int start = 0;
        int i = 0;
        while (i < length) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                starts.add(start);
                ends.add(i);
                i += c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n' ? 2 : 1;
                start = i;
            } else {
                i++;
            }
        }
        starts.add(start);
        ends.add(length);
    }

    /** @return the number of lines (a text ending with a line break has an empty last line) */
    public int lineCount() {
        return starts.size();
    }

    /** @return the offset of the first character of {@code line} (clamped to the text) */
    public int lineStart(int line) {
        return line < 0 ? 0 : line >= starts.size() ? length : starts.get(line);
    }

    /** @return the offset just before the line break that ends {@code line}, or the end of the text */
    public int lineEnd(int line) {
        return line < 0 ? 0 : line >= ends.size() ? length : ends.get(line);
    }

    /** @return the position of {@code offset} (clamped to the text) */
    public LinePosition position(int offset) {
        int o = Math.max(0, Math.min(offset, length));
        int lo = 0;
        int hi = starts.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (starts.get(mid) <= o) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return new LinePosition(lo, o - starts.get(lo));
    }

    /** @return the offset of a position; a line or character beyond the end is clamped to the line or text end */
    public int offset(int line, int character) {
        if (line >= starts.size()) {
            return length;
        }
        return Math.min(lineStart(line) + Math.max(character, 0), lineEnd(line));
    }
}
