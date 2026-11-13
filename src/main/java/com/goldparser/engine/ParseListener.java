package com.goldparser.engine;

/** Observer of parsing progress. All methods have empty defaults. */
public interface ParseListener {
    /** A token was read from the lexer. */
    default void tokenRead(Token token) { }

    /** A token was shifted; the automaton is now in {@code toState}. */
    default void shifted(Token token, int toState) { }

    /** A production was reduced. */
    default void reduced(Reduction reduction) { }

    /** The input was accepted. */
    default void accepted(Reduction root) { }

    /** A syntax error ended the parse. */
    default void syntaxError(ParseError.SyntaxError error) { }

    /** A lexical error ended the parse. */
    default void lexicalError(ParseError.LexicalError error) { }

    /** @return a listener forwarding to all {@code listeners} */
    static ParseListener composite(java.util.List<ParseListener> listeners) {
        java.util.List<ParseListener> copy = java.util.List.copyOf(listeners);
        return new ParseListener() {
            @Override public void tokenRead(Token t) { copy.forEach(l -> l.tokenRead(t)); }
            @Override public void shifted(Token t, int s) { copy.forEach(l -> l.shifted(t, s)); }
            @Override public void reduced(Reduction r) { copy.forEach(l -> l.reduced(r)); }
            @Override public void accepted(Reduction r) { copy.forEach(l -> l.accepted(r)); }
            @Override public void syntaxError(ParseError.SyntaxError e) { copy.forEach(l -> l.syntaxError(e)); }
            @Override public void lexicalError(ParseError.LexicalError e) { copy.forEach(l -> l.lexicalError(e)); }
        };
    }
}
