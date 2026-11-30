package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.DfaState;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * A DFA state record ({@code D}): index, accepting flag, accepted symbol, reserved, then (character set, target
 * state, reserved) triples.
 */
public record DfaStateEntry(RawRecord source, int number, DfaState state) implements TableEntry {
    private static final int FIRST_EDGE = 4;
    private static final int EDGE_WIDTH = 3;

    /**
     * @param r a DFA state record
     * @return the entry
     */
    public static DfaStateEntry from(RawRecord r) {
        DfaState.Builder b = DfaState.builder();
        if (r.bool(1)) {
            b.accept(r.integer(2));
        }
        for (int k = FIRST_EDGE; k + 1 < r.size(); k += EDGE_WIDTH) {
            b.edge(r.integer(k), r.integer(k + 1));
        }
        return new DfaStateEntry(r, r.integer(0), b.build());
    }

    @Override public Section section() { return Section.DFA; }

    @Override public OptionalInt index() { return OptionalInt.of(number); }

    @Override public OptionalInt stateNumber() { return OptionalInt.of(number); }

    @Override
    public RecordView view(NameResolver names) {
        List<String> lines = new ArrayList<>();
        String accepts = state.accepting() ? " accepts " + names.symbol(state.acceptSymbol()) : "";
        if (state.accepting()) {
            lines.add("accepts " + names.symbol(state.acceptSymbol()));
        }
        state.edges().forEach(e -> lines.add(names.charSet(e.charSetIndex()) + " -> " + names.state(e.target())));
        boolean initial = names.tables().initialDfa().orElse(-1) == number;
        return new RecordView("DFA state " + number + accepts + (initial ? " (initial)" : ""),
                "DFA state " + number, lines);
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "D" + number;
    }

    @Override public void registerIn(Tables.Builder tables) { tables.dfaState(number, state); }
}
