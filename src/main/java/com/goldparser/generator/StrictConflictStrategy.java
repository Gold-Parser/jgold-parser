package com.goldparser.generator;

/** The GOLD default: every conflict is an error. */
public final class StrictConflictStrategy implements ConflictResolutionStrategy {
    @Override
    public Resolution resolve(Conflict conflict) {
        return new Resolution.Unresolved("strict mode: conflicts are errors");
    }
}
