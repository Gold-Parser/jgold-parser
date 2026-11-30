package com.goldparser.inspect.table;

import com.goldparser.model.CharSet;

/** Shows every reference as its bare index. */
final class IndexNames implements NameResolver {
    private final Tables tables;
    private final CharSetFormatter formatter;

    IndexNames(Tables tables, CharSetFormatter formatter) {
        this.tables = tables;
        this.formatter = formatter;
    }

    @Override public Tables tables() { return tables; }

    @Override public String symbol(int index) { return "#" + index; }

    @Override public String charSet(int index) { return "set " + index; }

    @Override public String charSet(CharSet set) { return formatter.format(set); }

    @Override public String production(int index) { return "rule " + index; }

    @Override public String group(int index) { return "group " + index; }
}
