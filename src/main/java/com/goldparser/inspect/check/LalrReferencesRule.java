package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.table.Tables;
import com.goldparser.model.LalrAction;
import java.util.List;
import java.util.Map;

/** Every LALR action names an existing symbol and leads to an existing state or rule. */
public final class LalrReferencesRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        Tables t = table.tables();
        for (Map.Entry<Integer, List<LalrAction>> e : t.lalrStates().entrySet()) {
            String where = "LALR state " + e.getKey();
            for (LalrAction a : e.getValue()) {
                if (t.symbol(a.symbolId()).isEmpty()) {
                    findings.dangling(where + " action", "symbol", a.symbolId());
                }
                switch (a) {
                    case LalrAction.Shift s -> requireState(t, findings, where + " SHIFT", s.target());
                    case LalrAction.Goto g -> requireState(t, findings, where + " GOTO", g.target());
                    case LalrAction.Reduce r -> {
                        if (!t.productions().containsKey(r.target())) {
                            findings.dangling(where + " REDUCE", "rule", r.target());
                        }
                    }
                    case LalrAction.Accept accept -> { }
                }
            }
        }
    }

    private void requireState(Tables t, Findings findings, String where, int target) {
        if (!t.lalrStates().containsKey(target)) {
            findings.dangling(where, "LALR state", target);
        }
    }
}
