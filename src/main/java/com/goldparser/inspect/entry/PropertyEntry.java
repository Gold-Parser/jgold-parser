package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.io.RawRecord;
import java.util.List;
import java.util.OptionalInt;

/** A property record ({@code p}, EGT only): index, name, value. */
public record PropertyEntry(RawRecord source, int propertyIndex, String name, String value) implements TableEntry {
    /**
     * @param r a property record
     * @return the entry
     */
    public static PropertyEntry from(RawRecord r) {
        return new PropertyEntry(r, r.integer(0), r.string(1), r.string(2));
    }

    @Override public Section section() { return Section.PARAMETERS; }

    @Override public OptionalInt index() { return OptionalInt.of(propertyIndex); }

    @Override
    public RecordView view(NameResolver names) {
        String text = value.replace("\n", " ");
        return new RecordView("Property " + propertyIndex + ": " + name + " = " + text, "Property " + name,
                List.of("value " + text));
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return mode == MatchMode.BY_INDEX ? "p" + propertyIndex : "p|" + name;
    }
}
