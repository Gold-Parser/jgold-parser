package com.goldparser.generator;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorator that keeps the lexer NFA of the patterns another {@link DfaTableBuilder} compiles, so that it can be
 * inspected afterwards (the compiler does not expose it). Plug it in like {@link MinimizingDfaTableBuilder}.
 */
public final class NfaCapturingDfaBuilder implements DfaTableBuilder {
    private final DfaTableBuilder delegate;
    private LexerNfa nfa;

    /** @param delegate the builder that produces the DFA */
    public NfaCapturingDfaBuilder(DfaTableBuilder delegate) {
        this.delegate = Objects.requireNonNull(delegate);
    }

    @Override
    public DfaTables build(List<LexicalPattern> patterns, boolean caseSensitive, GenerationListener listener) {
        nfa = LexerNfa.build(patterns, caseSensitive);
        return delegate.build(patterns, caseSensitive, listener);
    }

    /** @return the NFA of the last build, empty if nothing was built yet */
    public Optional<LexerNfa> nfa() {
        return Optional.ofNullable(nfa);
    }
}
