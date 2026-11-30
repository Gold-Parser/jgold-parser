package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.table.Tables;

/** The initial states and the start symbol exist. */
public final class InitialStatesRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        Tables t = table.tables();
        if (!t.dfaStates().isEmpty() && !t.dfaStates().containsKey(t.initialDfa().orElse(-1))) {
            findings.add("Dangling index", "initial DFA state " + t.initialDfa().orElse(-1) + " does not exist");
        }
        if (!t.lalrStates().isEmpty() && !t.lalrStates().containsKey(t.initialLalr().orElse(-1))) {
            findings.add("Dangling index", "initial LALR state " + t.initialLalr().orElse(-1) + " does not exist");
        }
        t.startSymbol().stream().filter(s -> t.symbol(s).isEmpty())
                .forEach(s -> findings.add("Dangling index", "start symbol " + s + " does not exist"));
    }
}
