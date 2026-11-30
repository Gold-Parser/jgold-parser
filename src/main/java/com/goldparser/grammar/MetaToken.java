package com.goldparser.grammar;

import com.goldparser.engine.Position;

/**
 * A token of the GOLD meta-language.
 *
 * @param kind        token class
 * @param text        decoded text (quotes/brackets removed)
 * @param start       where the token starts in the source (inclusive)
 * @param end         where it ends (exclusive)
 * @param firstOnLine whether it is the first token of its line (used to find statement boundaries)
 */
public record MetaToken(Kind kind, String text, Position start, Position end, boolean firstOnLine) {

    /** Token classes. */
    public enum Kind {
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

    /** @return the one-based source line the token starts on */
    public int line() {
        return start.line();
    }

    public boolean isOp(String op) {
        return kind == Kind.OP && text.equals(op);
    }
}
