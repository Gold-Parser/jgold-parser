package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.table.Tables;
import com.goldparser.model.DfaState;
import java.util.Map;

/** Every DFA state accepts an existing symbol and its edges lead through existing sets to existing states. */
public final class DfaReferencesRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        Tables t = table.tables();
        for (Map.Entry<Integer, DfaState> e : t.dfaStates().entrySet()) {
            String where = "DFA state " + e.getKey();
            DfaState state = e.getValue();
            if (state.accepting() && t.symbol(state.acceptSymbol()).isEmpty()) {
                findings.dangling(where + " accept", "symbol", state.acceptSymbol());
            }
            state.edges().forEach(edge -> {
                if (!t.charSets().containsKey(edge.charSetIndex())) {
                    findings.dangling(where + " edge", "character set", edge.charSetIndex());
                }
                if (!t.dfaStates().containsKey(edge.target())) {
                    findings.dangling(where + " edge", "DFA state", edge.target());
                }
            });
        }
    }
}
