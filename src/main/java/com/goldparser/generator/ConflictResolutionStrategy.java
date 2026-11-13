package com.goldparser.generator;

/**
 * Strategy (GoF) deciding how LALR conflicts are settled. New policies are added by implementing this
 * interface; the table construction algorithm never changes (Open/Closed).
 */
@FunctionalInterface
public interface ConflictResolutionStrategy {

    /**
     * @param conflict the conflict to resolve
     * @return a {@link Resolution.Choose} or a {@link Resolution.Unresolved}
     */
    Resolution resolve(Conflict conflict);
}
