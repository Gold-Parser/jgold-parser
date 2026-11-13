package com.goldparser.generator;

import com.goldparser.model.LalrAction;

/** Outcome of asking a {@link ConflictResolutionStrategy} to settle a {@link Conflict}. */
public sealed interface Resolution {

    /**
     * The strategy chose one of the candidate actions.
     *
     * @param action the winning action
     * @param reason short explanation for diagnostics
     */
    record Choose(LalrAction action, String reason) implements Resolution { }

    /**
     * The strategy declines; the table builder reports the conflict as an error.
     *
     * @param reason short explanation for diagnostics
     */
    record Unresolved(String reason) implements Resolution { }
}
