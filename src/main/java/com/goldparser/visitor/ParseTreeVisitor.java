package com.goldparser.visitor;

import com.goldparser.engine.Reduction;
import com.goldparser.engine.Token;

/**
 * Visitor over the parse tree. Semantic processing (evaluation, AST construction, pretty printing) lives in
 * visitors, not in the grammar.
 *
 * @param <R> result type of a visit
 */
public interface ParseTreeVisitor<R> {

    /** @return the result for a leaf token */
    R visitToken(Token token);

    /** @return the result for an inner node; call {@code child.accept(this)} to recurse */
    R visitReduction(Reduction reduction);
}
