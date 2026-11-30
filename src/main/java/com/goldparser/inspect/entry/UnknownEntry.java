package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.io.RawRecord;
import java.util.List;

/** A record whose type letter this inspector does not know. */
public record UnknownEntry(RawRecord source) implements TableEntry {
    @Override public Section section() { return Section.OTHER; }

    @Override
    public RecordView view(NameResolver names) {
        return RecordView.of("Unknown record '" + source.type() + "' (" + source.size() + " fields)", List.of());
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return "?" + source.number();
    }
}
