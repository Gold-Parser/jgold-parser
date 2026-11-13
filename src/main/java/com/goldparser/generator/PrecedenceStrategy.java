package com.goldparser.generator;

import com.goldparser.model.LalrAction;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Resolves shift/reduce conflicts with operator precedence and associativity, the way yacc does: compare the
 * precedence of the lookahead terminal with that of the last terminal in the reducible production. Anything it
 * cannot decide is delegated to a fallback strategy. GOLD itself has no precedence declarations; this strategy
 * lets an ambiguous operator grammar be compiled without stratifying it into one rule per level.
 */
public final class PrecedenceStrategy implements ConflictResolutionStrategy {
    private final Map<String, Precedence> table = new HashMap<>();
    private final ConflictResolutionStrategy fallback;

    /**
     * @param fallback strategy used when precedence cannot decide
     */
    public PrecedenceStrategy(ConflictResolutionStrategy fallback) {
        this.fallback = Objects.requireNonNull(fallback);
    }

    /** Creates a strategy that fails on anything precedence cannot decide. */
    public PrecedenceStrategy() {
        this(new StrictConflictStrategy());
    }

    /**
     * Declares a precedence level for terminals.
     *
     * @param level         higher binds tighter
     * @param associativity associativity of the level
     * @param terminals     terminal names (for example {@code "+"} and {@code "-"})
     * @return this strategy
     */
    public PrecedenceStrategy level(int level, Associativity associativity, String... terminals) {
        for (String t : terminals) {
            table.put(t, new Precedence(level, associativity));
        }
        return this;
    }

    @Override
    public Resolution resolve(Conflict c) {
        LalrAction.Shift shift = c.shift();
        if (c.kind() == ConflictKind.SHIFT_REDUCE && shift != null && c.reduces().size() == 1) {
            LalrAction.Reduce reduce = c.reduces().get(0);
            Production p = c.productions().get(reduce.target());
            Symbol last = c.lastTerminal(p);
            Precedence tokenPrec = table.get(c.lookahead().name());
            Precedence rulePrec = last == null ? null : table.get(last.name());
            if (tokenPrec != null && rulePrec != null) {
                if (rulePrec.level() > tokenPrec.level()) {
                    return new Resolution.Choose(reduce, "rule precedence higher than '" + c.lookahead().name() + "'");
                }
                if (rulePrec.level() < tokenPrec.level()) {
                    return new Resolution.Choose(shift, "'" + c.lookahead().name() + "' binds tighter than the rule");
                }
                return tokenPrec.associativity() == Associativity.LEFT
                        ? new Resolution.Choose(reduce, "equal precedence, left associative")
                        : new Resolution.Choose(shift, "equal precedence, right associative");
            }
        }
        return fallback.resolve(c);
    }
}
