package com.goldparser.generator;

import com.goldparser.model.LalrAction;

/** Yacc-style defaults: shift beats reduce; between reductions the earlier production wins. */
public final class ShiftOverReduceStrategy implements ConflictResolutionStrategy {
    @Override
    public Resolution resolve(Conflict c) {
        LalrAction.Shift shift = c.shift();
        if (shift != null) {
            return new Resolution.Choose(shift, "shift preferred over reduce");
        }
        LalrAction first = c.reduces().stream()
                .min(java.util.Comparator.comparingInt(LalrAction.Reduce::target)).orElseThrow();
        return new Resolution.Choose(first, "earlier production preferred");
    }
}
