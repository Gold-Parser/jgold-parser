package com.goldparser.generator;

import com.goldparser.model.LalrAction;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.List;

/**
 * A table conflict presented to a {@link ConflictResolutionStrategy}.
 *
 * @param state       LALR state in which the conflict occurs
 * @param lookahead   the lookahead terminal
 * @param kind        shift/reduce or reduce/reduce
 * @param candidates  the competing actions (a Shift, if any, comes first)
 * @param productions the grammar's productions, indexable by {@link LalrAction.Reduce#target()}
 * @param symbols     the grammar's symbol table
 */
public record Conflict(int state, Symbol lookahead, ConflictKind kind, List<LalrAction> candidates,
                       List<Production> productions, List<Symbol> symbols) {
    public Conflict {
        candidates = List.copyOf(candidates);
    }

    /** @return the competing shift, or {@code null} for reduce/reduce conflicts */
    public LalrAction.Shift shift() {
        return candidates.stream().filter(LalrAction.Shift.class::isInstance)
                .map(LalrAction.Shift.class::cast).findFirst().orElse(null);
    }

    /** @return the competing reductions, in production order */
    public List<LalrAction.Reduce> reduces() {
        return candidates.stream().filter(LalrAction.Reduce.class::isInstance)
                .map(LalrAction.Reduce.class::cast).toList();
    }

    /**
     * @param p a production of this grammar
     * @return the last terminal of its handle, which yacc-style precedence uses; {@code null} if none
     */
    public Symbol lastTerminal(Production p) {
        for (int k = p.body().size() - 1; k >= 0; k--) {
            Symbol s = symbols.get(p.body().get(k));
            if (s.isTerminalLike()) {
                return s;
            }
        }
        return null;
    }

    /** @return a human-readable description */
    public String describe() {
        StringBuilder sb = new StringBuilder(kind == ConflictKind.SHIFT_REDUCE ? "Shift/reduce" : "Reduce/reduce")
                .append(" conflict in state ").append(state).append(" on ").append(lookahead.displayName()).append(':');
        for (LalrAction a : candidates) {
            sb.append("\n    ");
            switch (a) {
                case LalrAction.Shift s -> sb.append("shift to state ").append(s.target());
                case LalrAction.Reduce r -> {
                    Production p = productions.get(r.target());
                    sb.append("reduce ").append(symbols.get(p.head()).displayName()).append(" ::=");
                    if (p.isEmpty()) {
                        sb.append(" <>");
                    }
                    p.body().forEach(i -> sb.append(' ').append(symbols.get(i).displayName()));
                }
                default -> sb.append(a);
            }
        }
        return sb.toString();
    }
}
