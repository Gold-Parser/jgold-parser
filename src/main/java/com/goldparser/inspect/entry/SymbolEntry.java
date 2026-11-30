package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/** A symbol record ({@code S}): index, name, kind. */
public record SymbolEntry(RawRecord source, int symbolIndex, Symbol symbol) implements TableEntry {
    /**
     * @param r a symbol record
     * @return the entry
     */
    public static SymbolEntry from(RawRecord r) {
        int index = r.integer(0);
        return new SymbolEntry(r, index, Symbol.create(index, r.string(1), SymbolKind.fromCode(r.integer(2))));
    }

    @Override public Section section() { return Section.SYMBOLS; }

    @Override public OptionalInt index() { return OptionalInt.of(symbolIndex); }

    @Override public Optional<SymbolKind> symbolKind() { return Optional.of(symbol.kind()); }

    @Override
    public RecordView view(NameResolver names) {
        String described = symbol.kind() + " " + symbol.displayName();
        if (!symbol.isNonTerminal()) {
            return new RecordView("Symbol " + symbolIndex + ": " + described, "Symbol " + described, List.of());
        }
        int rules = names.tables().ruleCount(symbolIndex);
        String count = rules + (rules == 1 ? " rule" : " rules");
        return new RecordView("Symbol " + symbolIndex + ": " + described + " (" + count + ")",
                "Symbol " + described, List.of("rules " + rules));
    }

    @Override
    public String matchKey(MatchMode mode, NameResolver names) {
        return mode == MatchMode.BY_INDEX ? "S" + symbolIndex : "S|" + symbol.kind() + "|" + symbol.name();
    }

    @Override public void registerIn(Tables.Builder tables) { tables.symbol(symbolIndex, symbol); }
}
