package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrActionType;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/** An LALR state record ({@code L}): index, reserved, then (symbol, action, target, reserved) groups. */
public record LalrStateEntry(RawRecord source, int number, List<LalrAction> actions) implements TableEntry {
    private static final int FIRST_ACTION = 2;
    private static final int ACTION_WIDTH = 4;

    /** Copies {@code actions}. */
    public LalrStateEntry {
        actions = List.copyOf(actions);
    }

    /**
     * @param r an LALR state record
     * @return the entry
     */
    public static LalrStateEntry from(RawRecord r) {
        List<LalrAction> actions = new ArrayList<>();
        for (int k = FIRST_ACTION; k + 2 < r.size(); k += ACTION_WIDTH) {
            actions.add(LalrAction.of(LalrActionType.fromCode(r.integer(k + 1)), r.integer(k), r.integer(k + 2)));
        }
        return new LalrStateEntry(r, r.integer(0), actions);
    }

    @Override public Section section() { return Section.LALR; }

    @Override public OptionalInt index() { return OptionalInt.of(number); }

    @Override public OptionalInt stateNumber() { return OptionalInt.of(number); }

    @Override
    public RecordView view(NameResolver names) {
        boolean initial = names.tables().initialLalr().orElse(-1) == number;
        List<String> lines = actions.stream().map(a -> names.symbol(a.symbolId()) + "  " + describe(a, names)).toList();
        return new RecordView("LALR state " + number + (initial ? " (initial)" : ""), "LALR state " + number, lines);
    }

    private static String describe(LalrAction action, NameResolver names) {
        return switch (action) {
            case LalrAction.Shift s -> "SHIFT " + names.state(s.target());
            case LalrAction.Reduce r -> "REDUCE " + names.production(r.target());
            case LalrAction.Goto g -> "GOTO " + names.state(g.target());
            case LalrAction.Accept a -> "ACCEPT";
        };
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "L" + number;
    }

    @Override public void registerIn(Tables.Builder tables) { tables.lalrState(number, actions); }
}
