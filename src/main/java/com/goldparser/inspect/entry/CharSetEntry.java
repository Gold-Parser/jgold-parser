package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.CharSetFormatter;
import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.CharSet;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/** A character set record: {@code C} in a CGT (a string of the characters), {@code c} in an EGT (ranges). */
public record CharSetEntry(RawRecord source, int setIndex, CharSet set) implements TableEntry {
    /**
     * @param r a CGT {@code C} record
     * @return the entry
     */
    public static CharSetEntry fromCgt(RawRecord r) {
        return new CharSetEntry(r, r.integer(0), CharSet.of(r.string(1)));
    }

    /**
     * @param r an EGT {@code c} record: index, plane, range count, reserved, then (first, last) pairs
     * @return the entry
     */
    public static CharSetEntry fromEgt(RawRecord r) {
        if (r.integer(1) != 0) {
            throw new IllegalArgumentException("character set planes above 0 are not supported");
        }
        List<CharSet.Range> ranges = new ArrayList<>();
        for (int k = 0; k < r.integer(2); k++) {
            ranges.add(new CharSet.Range(r.integer(4 + 2 * k), r.integer(5 + 2 * k)));
        }
        return new CharSetEntry(r, r.integer(0), new CharSet(ranges));
    }

    @Override public Section section() { return Section.CHARSETS; }

    @Override public OptionalInt index() { return OptionalInt.of(setIndex); }

    @Override
    public RecordView view(NameResolver names) {
        return new RecordView("Character set " + setIndex + ": " + names.charSet(set),
                "Character set " + CharSetFormatter.full().format(set), List.of());
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return mode == MatchMode.BY_INDEX ? "c" + setIndex : "c|" + CharSetFormatter.full().format(set);
    }

    @Override public void registerIn(Tables.Builder tables) { tables.charSet(setIndex, set); }
}
