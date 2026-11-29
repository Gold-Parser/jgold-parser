package com.goldparser.engine;

import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.List;

/** Factory Method for tree nodes, so applications can substitute their own node creation (pooling, tracing...). */
public interface TokenFactory {

    /**
     * @param symbol   the token's symbol
     * @param text     the matched text
     * @param position start of the token (inclusive)
     * @param end      end of the token (exclusive)
     * @return a new token
     */
    Token createToken(Symbol symbol, String text, Position position, Position end);

    /** @return a new reduction */
    Reduction createReduction(Production production, Symbol head, List<ParseNode> children, Position position);
}
