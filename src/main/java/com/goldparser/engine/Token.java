package com.goldparser.engine;

import com.goldparser.model.Symbol;
import com.goldparser.visitor.ParseTreeVisitor;

/**
 * A lexical token: a terminal symbol, the text it matched and where it lies in the input.
 *
 * @param symbol   the terminal (or the Error / EOF special symbol)
 * @param text     the matched text
 * @param position start position (inclusive): absolute offset, line and column
 * @param end      end position (exclusive): the position just after the last character; equal to
 *                 {@code position} for an empty token such as EOF
 */
public record Token(Symbol symbol, String text, Position position, Position end) implements ParseNode {
    /** @return number of input characters the token spans */
    public int length() {
        return end.offset() - position.offset();
    }

    @Override
    public <R> R accept(ParseTreeVisitor<R> visitor) {
        return visitor.visitToken(this);
    }
}
