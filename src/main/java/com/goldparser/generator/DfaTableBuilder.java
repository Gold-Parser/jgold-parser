package com.goldparser.generator;

import java.util.List;

/**
 * Builds the lexer DFA. Kept separate from {@link LalrTableBuilder} (Interface Segregation) so that either
 * half of the generator can be replaced independently.
 */
public interface DfaTableBuilder {

    /**
     * @param patterns      the terminals to recognise
     * @param caseSensitive whether literals are matched case-sensitively
     * @param listener      receives warnings
     * @return the DFA tables
     */
    DfaTables build(List<LexicalPattern> patterns, boolean caseSensitive, GenerationListener listener);
}
