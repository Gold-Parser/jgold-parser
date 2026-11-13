package com.goldparser.grammar;

/**
 * A token of the GOLD meta-language.
 *
 * @param kind        token class
 * @param text        decoded text (quotes/brackets removed)
 * @param line        1-based source line
 * @param firstOnLine whether it is the first token of its line (used to find statement boundaries)
 */
record MetaToken(Kind kind, String text, int line, boolean firstOnLine) {

    /** Token classes. */
    enum Kind {
        /** {@code "Property Name"} */
        QUOTED,
        /** {@code 'literal'} with {@code ''} unescaped */
        STRING,
        /** {@code {Set Name}}, {@code {#65 .. #70}} or an attribute list (raw inner text) */
        SETREF,
        /** {@code [abc]}: decoded characters */
        SETLIT,
        /** {@code <Name>} (inner text; empty for {@code <>}) */
        NONTERM,
        /** bare word */
        IDENT,
        /** one of {@code = @= ::= | ( ) * + - ?} */
        OP
    }

    boolean isOp(String op) {
        return kind == Kind.OP && text.equals(op);
    }
}
