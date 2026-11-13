package com.goldparser.generator;

/** Builds LALR(1) action/goto tables. */
public interface LalrTableBuilder {

    /**
     * @param input    symbols and productions
     * @param strategy settles table conflicts
     * @param listener receives conflict notifications
     * @return the LALR tables
     * @throws GrammarCompilationException if conflicts remain unresolved
     */
    LalrTables build(LalrInput input, ConflictResolutionStrategy strategy, GenerationListener listener);
}
