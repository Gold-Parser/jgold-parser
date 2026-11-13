package com.goldparser.engine;

/**
 * Receives each reduction as soon as the engine builds it (bottom-up, in parse order). This is the hook for
 * on-the-fly semantic actions kept entirely outside the grammar; for whole-tree processing use a
 * {@link com.goldparser.visitor.ParseTreeVisitor} instead.
 */
@FunctionalInterface
public interface SemanticActionListener {

    /** @param reduction the reduction that was just created */
    void onReduction(Reduction reduction);
}
