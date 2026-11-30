package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import java.util.List;

/** The parameter record of a CGT ({@code P}): name, version, author, about, case sensitivity, start symbol. */
public record ParametersEntry(RawRecord source, String name, String version, String author, String about,
                              boolean caseSensitive, int startSymbol) implements TableEntry {
    /**
     * @param r a parameter record
     * @return the entry
     */
    public static ParametersEntry from(RawRecord r) {
        return new ParametersEntry(r, r.string(0), r.string(1), r.string(2), r.string(3), r.bool(4), r.integer(5));
    }

    @Override public Section section() { return Section.PARAMETERS; }

    @Override
    public RecordView view(NameResolver names) {
        return RecordView.of("Parameters", List.of("Name: " + name, "Version: " + version, "Author: " + author,
                "About: " + about, "Case sensitive: " + caseSensitive,
                "Start symbol: " + names.symbol(startSymbol)));
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "P";
    }

    @Override public void registerIn(Tables.Builder tables) { tables.startSymbol(startSymbol); }
}
