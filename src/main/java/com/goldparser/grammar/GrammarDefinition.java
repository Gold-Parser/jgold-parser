package com.goldparser.grammar;

import com.goldparser.model.GrammarProperties;
import java.util.List;

/**
 * The compiler's input: a complete, validated-by-construction description of a grammar. It is produced
 * either by {@link GrammarBuilder} (programmatic) or by {@link MetaLanguageParser} (GOLD {@code .grm} text).
 *
 * @param properties   descriptive properties
 * @param startSymbol  start nonterminal name, or {@code null} to use the first rule
 * @param terminals    declared terminals, in declaration order
 * @param groups       lexical groups
 * @param productions  productions, in declaration order
 */
public record GrammarDefinition(GrammarProperties properties, String startSymbol, List<TerminalDef> terminals,
                                List<GroupDef> groups, List<ProductionDef> productions) {
    public GrammarDefinition {
        terminals = List.copyOf(terminals);
        groups = List.copyOf(groups);
        productions = List.copyOf(productions);
    }
}
