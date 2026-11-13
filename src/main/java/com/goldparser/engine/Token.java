package com.goldparser.engine;

import com.goldparser.model.Symbol;
import com.goldparser.visitor.ParseTreeVisitor;

/**
 * A lexical token: a terminal symbol, the text it matched and where.
 *
 * @param symbol   the terminal (or the Error / EOF special symbol)
 * @param text     the matched text
 * @param position start position
 */
public record Token(Symbol symbol, String text, Position position) implements ParseNode {
    @Override
    public <R> R accept(ParseTreeVisitor<R> visitor) {
        return visitor.visitToken(this);
    }
}
