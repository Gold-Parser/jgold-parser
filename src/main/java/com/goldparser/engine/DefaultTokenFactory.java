package com.goldparser.engine;

import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.List;

/** Creates the plain {@link Token} and {@link Reduction} records. */
public final class DefaultTokenFactory implements TokenFactory {
    @Override
    public Token createToken(Symbol symbol, String text, Position position, Position end) {
        return new Token(symbol, text, position, end);
    }

    @Override
    public Reduction createReduction(Production production, Symbol head, List<ParseNode> children,
                                     Position position) {
        return new Reduction(production, head, children, position);
    }
}
