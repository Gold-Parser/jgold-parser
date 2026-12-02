package com.goldparser.decompile;

import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;

/**
 * Whether the lexer of a compiled grammar tells upper and lower case apart. GOLD tables do not record it, and the
 * flag of a table that came from another tool may be wrong, so the lexer is looked at: a case-insensitive lexer
 * matches a letter of a literal with the set of both its cases, a case-sensitive one with the letter alone.
 */
public final class CaseSensitivity {
    private CaseSensitivity() { }

    /**
     * @param grammar a compiled grammar
     * @return {@code true} if the table says so or the DFA has more edges for a single letter than for a letter in
     *         both cases; {@code false} otherwise, which includes a lexer with no letters to tell by
     */
    public static boolean of(CompiledGrammar grammar) {
        if (grammar.properties().caseSensitive()) {
            return true;
        }
        int alone = 0;
        int bothCases = 0;
        for (CharSet set : grammar.charSets()) {
            if (set.size() == 1 && RegexAlgebra.isCased(set.ranges().get(0).lo())) {
                alone++;
            } else if (set.size() == 2 && Character.isLetter(set.ranges().get(0).lo())
                    && set.withCaseVariants().equals(set)) {
                bothCases++;
            }
        }
        return alone > bothCases;
    }
}
