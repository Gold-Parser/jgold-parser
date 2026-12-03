package com.goldparser.model;

import java.util.List;

/**
 * A lexical group: a start symbol, an end symbol and a container token produced for the whole span.
 * Typical uses are block comments and line comments.
 *
 * @param name            group name, for example "Comment Block"
 * @param containerSymbol symbol index of the container token, or -1 to discard the content
 * @param startSymbol     symbol index of the group start
 * @param endSymbol       symbol index of the group end, or -1 for "end of line" line groups
 * @param advance         token or character advance
 * @param ending          open or closed ending
 * @param nesting         indices (into the grammar's group list) of groups that may nest inside this one
 */
public record LexicalGroup(String name, int containerSymbol, int startSymbol, int endSymbol,
                           AdvanceMode advance, EndingMode ending, List<Integer> nesting) {
    public LexicalGroup {
        nesting = List.copyOf(nesting);
    }

    /** @return whether this is a line group, like a line comment: its end (the line break) is not part of it */
    public boolean isLineGroup() {
        return endSymbol < 0 || ending == EndingMode.OPEN;
    }
}
