package com.goldparser.lsp.analysis;

import java.util.List;

/**
 * A rule definition split into its alternatives.
 *
 * @param statement    index of the definition
 * @param head         the nonterminal defined
 * @param alternatives the bodies; an empty list is the empty production
 */
public record Rule(int statement, String head, List<List<RuleSymbol>> alternatives) {
    public Rule {
        alternatives = List.copyOf(alternatives);
    }
}
