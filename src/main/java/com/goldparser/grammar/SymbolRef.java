package com.goldparser.grammar;

/**
 * A by-name reference to a symbol inside a production body. References are resolved against the symbol
 * table when the grammar is compiled.
 */
public sealed interface SymbolRef {

    /** @return the referenced name */
    String name();

    /**
     * A reference to a terminal. If no terminal of that name is declared, a literal terminal matching the
     * name's text is created implicitly (this is how {@code '+'} and bare keywords work in GOLD).
     */
    record TerminalRef(String name) implements SymbolRef { }

    /** A reference to a nonterminal (name without angle brackets). */
    record NonTerminalRef(String name) implements SymbolRef { }

    /** @return a terminal (or implicit literal) reference */
    static SymbolRef terminal(String name) { return new TerminalRef(name); }
    /** @return an implicit-literal reference, an alias of {@link #terminal(String)} */
    static SymbolRef literal(String text) { return new TerminalRef(text); }
    /** @return a nonterminal reference */
    static SymbolRef nonTerminal(String name) { return new NonTerminalRef(name); }

    /**
     * Parses a compact textual form: {@code <Name>} is a nonterminal, {@code 'text'} a literal, anything else a
     * terminal name.
     *
     * @param text the textual form
     * @return the reference
     */
    static SymbolRef parse(String text) {
        if (text.length() >= 2 && text.startsWith("<") && text.endsWith(">")) {
            return nonTerminal(text.substring(1, text.length() - 1));
        }
        if (text.length() >= 2 && text.startsWith("'") && text.endsWith("'")) {
            return literal(text.substring(1, text.length() - 1));
        }
        return terminal(text);
    }
}
