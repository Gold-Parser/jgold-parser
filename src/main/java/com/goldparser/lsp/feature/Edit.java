package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.TextSpan;

/**
 * A change to a text.
 *
 * @param span    the characters to replace; empty to insert
 * @param newText what to put there
 */
public record Edit(TextSpan span, String newText) {
    /** @return an edit that inserts text at an offset */
    public static Edit insert(int offset, String text) {
        return new Edit(new TextSpan(offset, offset), text);
    }

    /** @return an edit that deletes a span */
    public static Edit delete(TextSpan span) {
        return new Edit(span, "");
    }
}
