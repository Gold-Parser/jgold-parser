package com.goldparser.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A state of the lexer DFA.
 *
 * @param acceptSymbol symbol index accepted in this state, or {@link #NO_ACCEPT}
 * @param edges        outgoing transitions
 */
public record DfaState(int acceptSymbol, List<DfaEdge> edges) {

    /** Marker for a non-accepting state. */
    public static final int NO_ACCEPT = -1;

    public DfaState {
        edges = List.copyOf(edges);
    }

    /** @return {@code true} if this state accepts a symbol */
    public boolean accepting() {
        return acceptSymbol >= 0;
    }

    /** @return a fluent builder for DFA states */
    public static Builder builder() {
        return new Builder();
    }

    /** Builder for {@link DfaState}. */
    public static final class Builder {
        private int accept = NO_ACCEPT;
        private final List<DfaEdge> edges = new ArrayList<>();

        /** Marks the state as accepting {@code symbolIndex}. */
        public Builder accept(int symbolIndex) {
            this.accept = symbolIndex;
            return this;
        }

        /** Adds a transition. */
        public Builder edge(int charSetIndex, int target) {
            edges.add(new DfaEdge(charSetIndex, target));
            return this;
        }

        /** @return the immutable state */
        public DfaState build() {
            return new DfaState(accept, edges);
        }
    }
}
