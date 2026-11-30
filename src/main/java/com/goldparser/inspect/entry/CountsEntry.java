package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import java.util.ArrayList;
import java.util.List;

/** The table-count record ({@code T} in a CGT, {@code t} in an EGT): the size of each table. */
public record CountsEntry(RawRecord source, int[] counts) implements TableEntry {
    /** The tables in the order of the record; a CGT has no groups. */
    public static final List<String> TABLES = List.of("symbols", "character sets", "rules", "DFA states",
            "LALR states", "groups");

    /**
     * @param r a table-count record
     * @return the entry
     */
    public static CountsEntry from(RawRecord r) {
        int[] counts = new int[r.size()];
        for (int k = 0; k < counts.length; k++) {
            counts[k] = r.integer(k);
        }
        return new CountsEntry(r, counts);
    }

    @Override public Section section() { return Section.SUMMARY; }

    @Override
    public RecordView view(NameResolver names) {
        List<String> lines = new ArrayList<>();
        for (int k = 0; k < counts.length && k < TABLES.size(); k++) {
            lines.add(TABLES.get(k) + ": " + counts[k]);
        }
        return RecordView.of("Table counts", lines);
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "t";
    }

    @Override public void registerIn(Tables.Builder tables) { tables.declaredCounts(counts); }
}
