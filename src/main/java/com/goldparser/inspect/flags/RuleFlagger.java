package com.goldparser.inspect.flags;

import com.goldparser.inspect.table.Tables;
import com.goldparser.model.Production;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds the rules a parser engine can simplify or has to treat specially. */
public final class RuleFlagger {
    /**
     * @param tables the file's tables
     * @return the flags of each rule that has any, in rule order
     */
    public Map<Production, List<RuleFlag>> flag(Tables tables) {
        Map<Production, List<RuleFlag>> flagged = new LinkedHashMap<>();
        for (Production rule : tables.allProductions()) {
            List<RuleFlag> flags = flagsOf(rule, tables);
            if (!flags.isEmpty()) {
                flagged.put(rule, flags);
            }
        }
        return flagged;
    }

    private List<RuleFlag> flagsOf(Production rule, Tables tables) {
        List<RuleFlag> flags = new ArrayList<>();
        List<Integer> body = rule.body();
        if (body.isEmpty()) {
            flags.add(RuleFlag.EMPTY);
        } else if (body.size() == 1 && isNonTerminal(body.get(0), tables)) {
            flags.add(RuleFlag.TRIMMABLE);
        }
        if (!body.isEmpty() && body.get(0) == rule.head()) {
            flags.add(RuleFlag.LEFT_RECURSIVE);
        }
        if (body.size() > 1 && body.get(body.size() - 1) == rule.head()) {
            flags.add(RuleFlag.RIGHT_RECURSIVE);
        }
        return flags;
    }

    private boolean isNonTerminal(int symbol, Tables tables) {
        return tables.symbol(symbol).map(s -> s.isNonTerminal()).orElse(false);
    }
}
