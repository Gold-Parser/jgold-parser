package com.goldparser.model;

/**
 * A nonterminal: the head of one or more productions.
 *
 * @param index position in the symbol table
 * @param name  name without angle brackets
 */
public record NonTerminal(int index, String name) implements Symbol {
    @Override
    public SymbolKind kind() {
        return SymbolKind.NON_TERMINAL;
    }
}
