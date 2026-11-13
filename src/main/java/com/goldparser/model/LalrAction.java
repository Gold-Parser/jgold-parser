package com.goldparser.model;

/**
 * An entry of the LALR(1) action/goto table. The sealed hierarchy lets the engine and the table
 * serializers switch exhaustively over the four GOLD action kinds.
 */
public sealed interface LalrAction {

    /** @return the lookahead terminal (SHIFT/REDUCE/ACCEPT) or nonterminal (GOTO) this entry is keyed on */
    int symbolId();

    /** @return the action kind */
    LalrActionType type();

    /** @return target state (SHIFT/GOTO), production index (REDUCE) or 0 (ACCEPT) */
    int target();

    /** Push the lookahead and go to {@code target}. */
    record Shift(int symbolId, int target) implements LalrAction {
        @Override public LalrActionType type() { return LalrActionType.SHIFT; }
    }

    /** Reduce by production {@code target}. */
    record Reduce(int symbolId, int target) implements LalrAction {
        @Override public LalrActionType type() { return LalrActionType.REDUCE; }
    }

    /** After a reduction, go to {@code target} on the reduced nonterminal. */
    record Goto(int symbolId, int target) implements LalrAction {
        @Override public LalrActionType type() { return LalrActionType.GOTO; }
    }

    /** Accept the input. */
    record Accept(int symbolId) implements LalrAction {
        @Override public LalrActionType type() { return LalrActionType.ACCEPT; }
        @Override public int target() { return 0; }
    }

    /**
     * Factory used by deserializers.
     *
     * @param type     action kind
     * @param symbolId keyed symbol
     * @param target   state / production / ignored
     * @return the matching action record
     */
    static LalrAction of(LalrActionType type, int symbolId, int target) {
        return switch (type) {
            case SHIFT -> new Shift(symbolId, target);
            case REDUCE -> new Reduce(symbolId, target);
            case GOTO -> new Goto(symbolId, target);
            case ACCEPT -> new Accept(symbolId);
        };
    }
}
