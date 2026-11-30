package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.io.RawRecord;
import java.util.List;

/**
 * A record that has a known type but does not have the fields that type needs.
 *
 * @param source  the record
 * @param section where the record would have appeared
 * @param reason  what is wrong with it
 */
public record MalformedEntry(RawRecord source, Section section, String reason) implements TableEntry {
    @Override
    public RecordView view(NameResolver names) {
        return new RecordView("Malformed record '" + source.type() + "' (" + source.size() + " fields)",
                "Record " + source.number() + " '" + source.type() + "'", List.of("problem: " + reason));
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "!" + source.number();
    }

    @Override public boolean isMalformed() { return true; }
}
