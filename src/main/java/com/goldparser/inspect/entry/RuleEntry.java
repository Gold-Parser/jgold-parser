package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.Production;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/** A rule record ({@code R}): index, head, reserved, then the symbols of the body. */
public record RuleEntry(RawRecord source, Production rule) implements TableEntry {
    /**
     * @param r a rule record
     * @return the entry
     */
    public static RuleEntry from(RawRecord r) {
        List<Integer> body = new ArrayList<>();
        for (int k = 3; k < r.size(); k++) {
            body.add(r.integer(k));
        }
        return new RuleEntry(r, new Production(r.integer(0), r.integer(1), body));
    }

    @Override public Section section() { return Section.RULES; }

    @Override public OptionalInt index() { return OptionalInt.of(rule.index()); }

    @Override
    public RecordView view(NameResolver names) {
        String text = names.production(rule);
        return new RecordView("Rule " + rule.index() + ": " + text, "Rule " + text, List.of());
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return mode == MatchMode.BY_INDEX ? "R" + rule.index() : "R|" + names.production(rule);
    }

    @Override public void registerIn(Tables.Builder tables) { tables.production(rule.index(), rule); }
}
