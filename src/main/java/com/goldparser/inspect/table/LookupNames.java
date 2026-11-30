package com.goldparser.inspect.table;

import com.goldparser.model.CharSet;
import com.goldparser.model.Production;
import java.util.Optional;

/** Looks every reference up and writes the name, marking references that point nowhere. */
final class LookupNames implements NameResolver {
    private final Tables tables;
    private final CharSetFormatter formatter;

    LookupNames(Tables tables, CharSetFormatter formatter) {
        this.tables = tables;
        this.formatter = formatter;
    }

    @Override public Tables tables() { return tables; }

    @Override
    public String symbol(int index) {
        return tables.symbol(index).map(s -> s.displayName()).orElse("#" + index + " (missing)");
    }

    @Override
    public String charSet(int index) {
        return Optional.ofNullable(tables.charSets().get(index)).map(this::charSet)
                .orElse("set " + index + " (missing)");
    }

    @Override public String charSet(CharSet set) { return formatter.format(set); }

    @Override
    public String production(int index) {
        Production p = tables.productions().get(index);
        return p == null ? "rule " + index + " (missing)" : production(p);
    }

    @Override
    public String group(int index) {
        return Optional.ofNullable(tables.groups().get(index)).map(g -> g.name())
                .orElse("group " + index + " (missing)");
    }
}
