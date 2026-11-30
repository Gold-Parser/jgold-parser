package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import java.util.List;

/** The initial-states record ({@code I}): the DFA state and the LALR state to start in. */
public record InitialStatesEntry(RawRecord source, int dfa, int lalr) implements TableEntry {
    /**
     * @param r an initial-states record
     * @return the entry
     */
    public static InitialStatesEntry from(RawRecord r) {
        return new InitialStatesEntry(r, r.integer(0), r.integer(1));
    }

    @Override public Section section() { return Section.INITIAL; }

    @Override
    public RecordView view(NameResolver names) {
        return new RecordView("Initial states: DFA " + dfa + ", LALR " + lalr, "Initial states",
                List.of("DFA " + dfa, "LALR " + lalr));
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "I";
    }

    @Override public void registerIn(Tables.Builder tables) { tables.initialStates(dfa, lalr); }
}
