package com.goldparser.engine;

import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.List;

/** Factory Method for tree nodes, so applications can substitute their own node creation (pooling, tracing...). */
public interface TokenFactory {

    /** @return a new token */
    Token createToken(Symbol symbol, String text, Position position);

    /** @return a new reduction */
    Reduction createReduction(Production production, Symbol head, List<ParseNode> children, Position position);
}
