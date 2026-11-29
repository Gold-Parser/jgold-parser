package com.goldparser.generator;

/**
 * Observer of grammar compilation: progress, warnings and conflicts. Every method has an empty default so
 * implementers override only what they care about (Interface Segregation).
 */
public interface GenerationListener {

    /** Called when a compilation stage begins. */
    default void stageStarted(String stage) { }

    /** Called when a compilation stage ends, with a one-line summary. */
    default void stageCompleted(String stage, String summary) { }

    /** Called for non-fatal problems, such as ambiguous lexical definitions. */
    default void warning(String message) { }

    /**
     * A warning about a place in the grammar source.
     *
     * @param message the warning
     * @param start   start of the text concerned
     * @param end     end of the text concerned (exclusive)
     */
    default void warning(String message, com.goldparser.engine.Position start, com.goldparser.engine.Position end) {
        warning(message);
    }

    /** Called for every table conflict, before resolution. */
    default void conflictDetected(Conflict conflict) { }

    /** Called when a strategy has settled a conflict. */
    default void conflictResolved(Conflict conflict, Resolution.Choose choice) { }

    /** @return a listener that ignores everything */
    static GenerationListener silent() {
        return new GenerationListener() { };
    }

    /** @return a listener that forwards every event to all {@code listeners} */
    static GenerationListener composite(GenerationListener... listeners) {
        return new GenerationListener() {
            @Override public void stageStarted(String s) { for (var l : listeners) l.stageStarted(s); }
            @Override public void stageCompleted(String s, String d) { for (var l : listeners) l.stageCompleted(s, d); }
            @Override public void warning(String m) { for (var l : listeners) l.warning(m); }
            @Override public void warning(String m, com.goldparser.engine.Position s, com.goldparser.engine.Position e) {
                for (var l : listeners) l.warning(m, s, e);
            }
            @Override public void conflictDetected(Conflict c) { for (var l : listeners) l.conflictDetected(c); }
            @Override public void conflictResolved(Conflict c, Resolution.Choose r) {
                for (var l : listeners) l.conflictResolved(c, r);
            }
        };
    }
}
