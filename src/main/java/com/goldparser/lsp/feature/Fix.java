package com.goldparser.lsp.feature;

import java.util.List;

/**
 * A suggested change that resolves a problem.
 *
 * @param title     what it does, as the editor shows it
 * @param edits     the changes, which do not overlap
 * @param preferred whether it is the likeliest fix
 */
record Fix(String title, List<Edit> edits, boolean preferred) {
    Fix {
        edits = List.copyOf(edits);
    }
}
