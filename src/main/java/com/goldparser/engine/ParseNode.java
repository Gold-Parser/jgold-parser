package com.goldparser.engine;

import com.goldparser.model.Symbol;
import com.goldparser.visitor.ParseTreeVisitor;

/**
 * A node of the parse tree: either a {@link Token} (leaf) or a {@link Reduction} (inner node). The hierarchy
 * is sealed and traversed with a {@link ParseTreeVisitor} (Visitor pattern).
 */
public sealed interface ParseNode permits Token, Reduction {

    /** @return the grammar symbol of this node (the head nonterminal for reductions) */
    Symbol symbol();

    /** @return where this node starts in the input (inclusive) */
    Position position();

    /** @return where this node ends in the input (exclusive): the position just after its last character */
    Position end();

    /**
     * Double-dispatch entry point.
     *
     * @param visitor the visitor
     * @param <R>     result type
     * @return whatever the visitor returns
     */
    <R> R accept(ParseTreeVisitor<R> visitor);
}
