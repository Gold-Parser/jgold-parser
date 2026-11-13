package com.goldparser.model;

/**
 * A grammar symbol. The hierarchy is sealed so that {@code switch} pattern matching over symbols is
 * exhaustive, and all variants honour the same contract (Liskov): each has a table index, a name and a
 * {@link SymbolKind}.
 */
public sealed interface Symbol permits Terminal, NonTerminal, SpecialSymbol {

    /** @return position of this symbol in the symbol table */
    int index();

    /** @return the symbol name without decoration (no angle brackets) */
    String name();

    /** @return the kind of this symbol */
    SymbolKind kind();

    /** @return {@code true} for everything the lexer can produce (terminals and specials) */
    default boolean isTerminalLike() {
        return kind() != SymbolKind.NON_TERMINAL;
    }

    /** @return {@code true} for nonterminals */
    default boolean isNonTerminal() {
        return kind() == SymbolKind.NON_TERMINAL;
    }

    /** @return a printable form: nonterminals in angle brackets, literals quoted when needed */
    default String displayName() {
        if (isNonTerminal()) {
            return "<" + name() + ">";
        }
        boolean plain = !name().isEmpty() && name().chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '_');
        return plain || kind() == SymbolKind.END_OF_FILE || kind() == SymbolKind.ERROR
                ? name() : "'" + name() + "'";
    }

    /**
     * Factory method creating the right {@link Symbol} variant for a kind.
     *
     * @param index position in the symbol table
     * @param name  symbol name
     * @param kind  symbol kind
     * @return a new symbol
     */
    static Symbol create(int index, String name, SymbolKind kind) {
        return switch (kind) {
            case NON_TERMINAL -> new NonTerminal(index, name);
            case END_OF_FILE, ERROR -> new SpecialSymbol(index, name, kind);
            default -> new Terminal(index, name, kind);
        };
    }
}
