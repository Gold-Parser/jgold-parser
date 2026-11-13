package com.goldparser.model;

/**
 * A terminal symbol recognised by the DFA lexer or created by a lexical group.
 *
 * @param index position in the symbol table
 * @param name  terminal name
 * @param kind  one of TERMINAL, NOISE, GROUP_START, GROUP_END or COMMENT_LINE
 */
public record Terminal(int index, String name, SymbolKind kind) implements Symbol {
    public Terminal {
        if (kind == SymbolKind.NON_TERMINAL || kind == SymbolKind.END_OF_FILE || kind == SymbolKind.ERROR) {
            throw new IllegalArgumentException("Not a terminal kind: " + kind);
        }
    }
}
