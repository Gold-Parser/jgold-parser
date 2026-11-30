package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.AdvanceMode;
import com.goldparser.model.EndingMode;
import com.goldparser.model.LexicalGroup;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * A lexical group record ({@code g}, EGT only): index, name, container, start, end, advance mode, ending mode,
 * reserved, nesting count, then the nested group indices.
 */
public record GroupEntry(RawRecord source, int groupIndex, LexicalGroup group) implements TableEntry {
    private static final int NESTING_COUNT = 8;

    /**
     * @param r a group record
     * @return the entry
     */
    public static GroupEntry from(RawRecord r) {
        int count = r.integer(NESTING_COUNT);
        if (r.size() != NESTING_COUNT + 1 + count) {
            throw new IllegalArgumentException("group record has " + r.size() + " fields, expected "
                    + (NESTING_COUNT + 1 + count));
        }
        List<Integer> nesting = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            nesting.add(r.integer(NESTING_COUNT + 1 + k));
        }
        LexicalGroup group = new LexicalGroup(r.string(1), r.integer(2), r.integer(3), r.integer(4),
                AdvanceMode.values()[r.integer(5)], EndingMode.values()[r.integer(6)], nesting);
        return new GroupEntry(r, r.integer(0), group);
    }

    @Override public Section section() { return Section.GROUPS; }

    @Override public OptionalInt index() { return OptionalInt.of(groupIndex); }

    @Override
    public RecordView view(NameResolver names) {
        List<String> nested = group.nesting().stream().map(names::group).toList();
        return new RecordView("Group " + groupIndex + ": " + group.name(), "Group " + group.name(), List.of(
                "container " + names.symbol(group.containerSymbol()),
                "start " + names.symbol(group.startSymbol()),
                "end " + names.symbol(group.endSymbol()),
                "advance " + group.advance().name().toLowerCase(),
                "ending " + group.ending().name().toLowerCase(),
                "nesting " + (nested.isEmpty() ? "none" : String.join(", ", nested))));
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return mode == MatchMode.BY_INDEX ? "g" + groupIndex : "g|" + group.name();
    }

    @Override public void registerIn(Tables.Builder tables) { tables.group(groupIndex, group); }
}
