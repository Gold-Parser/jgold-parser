package com.goldparser.grammar;

import java.util.List;

/**
 * One production of a grammar definition.
 *
 * @param head head nonterminal name (without angle brackets)
 * @param body symbol references, empty for a nullable production
 */
public record ProductionDef(String head, List<SymbolRef> body) {
    public ProductionDef {
        body = List.copyOf(body);
    }
}
