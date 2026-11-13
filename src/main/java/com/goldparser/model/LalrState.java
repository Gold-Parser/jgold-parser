package com.goldparser.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** One state of the LALR(1) automaton: the actions available per symbol. */
public final class LalrState {
    private final List<LalrAction> actions;
    private final Map<Integer, LalrAction> bySymbol = new HashMap<>();

    /**
     * @param actions all entries of the state (at most one per symbol)
     * @throws IllegalArgumentException if two entries share a symbol
     */
    public LalrState(List<LalrAction> actions) {
        this.actions = List.copyOf(actions);
        for (LalrAction a : this.actions) {
            if (bySymbol.put(a.symbolId(), a) != null) {
                throw new IllegalArgumentException("Duplicate LALR entry for symbol " + a.symbolId());
            }
        }
    }

    /** @return all entries, in table order */
    public List<LalrAction> actions() {
        return actions;
    }

    /**
     * @param symbolId a symbol index
     * @return the entry for that symbol, if any
     */
    public Optional<LalrAction> actionFor(int symbolId) {
        return Optional.ofNullable(bySymbol.get(symbolId));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LalrState s && actions.equals(s.actions);
    }

    @Override
    public int hashCode() {
        return actions.hashCode();
    }

    @Override
    public String toString() {
        return "LalrState" + actions;
    }
}
