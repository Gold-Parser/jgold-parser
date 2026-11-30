package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.table.Tables;
import com.goldparser.model.LexicalGroup;
import java.util.Map;
import java.util.stream.IntStream;

/** Every group names existing symbols and existing nested groups. */
public final class GroupReferencesRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        Tables t = table.tables();
        for (Map.Entry<Integer, LexicalGroup> e : t.groups().entrySet()) {
            String where = "group " + e.getKey();
            LexicalGroup g = e.getValue();
            IntStream.of(g.containerSymbol(), g.startSymbol(), g.endSymbol()).filter(s -> t.symbol(s).isEmpty())
                    .forEach(s -> findings.dangling(where, "symbol", s));
            g.nesting().stream().filter(n -> !t.groups().containsKey(n))
                    .forEach(n -> findings.dangling(where + " nesting", "group", n));
        }
    }
}
