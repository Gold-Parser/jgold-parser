package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.table.Tables;
import com.goldparser.model.Production;

/** Each rule has a nonterminal as its head and only existing symbols in its body. */
public final class RuleReferencesRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        Tables t = table.tables();
        for (Production rule : t.allProductions()) {
            String where = "rule " + rule.index();
            t.symbol(rule.head()).ifPresentOrElse(head -> {
                if (!head.isNonTerminal()) {
                    findings.add("Wrong kind", where + " has a head that is not a nonterminal");
                }
            }, () -> findings.dangling(where + " head", "symbol", rule.head()));
            rule.body().stream().filter(s -> t.symbol(s).isEmpty())
                    .forEach(s -> findings.dangling(where + " body", "symbol", s));
        }
    }
}
