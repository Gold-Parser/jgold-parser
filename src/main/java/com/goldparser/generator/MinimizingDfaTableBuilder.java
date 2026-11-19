package com.goldparser.generator;

import java.util.List;
import java.util.Objects;

/**
 * Decorator that minimizes the DFA another {@link DfaTableBuilder} produces (see {@link DfaMinimizer}). The compiler
 * is unaware of it: plug it in with {@code GrammarCompiler.builder().dfaBuilder(new MinimizingDfaTableBuilder(...))}.
 */
public final class MinimizingDfaTableBuilder implements DfaTableBuilder {
    /** The stage name reported to the {@link GenerationListener}. */
    public static final String STAGE = "DFA minimization";

    private final DfaTableBuilder delegate;
    private final DfaMinimizer minimizer;

    /** @param delegate the builder whose result is minimized */
    public MinimizingDfaTableBuilder(DfaTableBuilder delegate) {
        this(delegate, new DfaMinimizer());
    }

    /**
     * @param delegate  the builder whose result is minimized
     * @param minimizer the minimization algorithm
     */
    public MinimizingDfaTableBuilder(DfaTableBuilder delegate, DfaMinimizer minimizer) {
        this.delegate = Objects.requireNonNull(delegate);
        this.minimizer = Objects.requireNonNull(minimizer);
    }

    @Override
    public DfaTables build(List<LexicalPattern> patterns, boolean caseSensitive, GenerationListener listener) {
        DfaTables full = delegate.build(patterns, caseSensitive, listener);
        listener.stageStarted(STAGE);
        DfaTables minimal = minimizer.minimize(full);
        listener.stageCompleted(STAGE, full.states().size() + " -> " + minimal.states().size() + " states, "
                + full.charSets().size() + " -> " + minimal.charSets().size() + " character sets");
        return minimal;
    }
}
