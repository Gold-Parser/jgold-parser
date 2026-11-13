package com.goldparser.generator;

import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.List;

/**
 * Input of a {@link LalrTableBuilder}: the resolved symbol table and productions.
 *
 * @param symbols     the symbol table (EOF and Error included)
 * @param productions the productions (an augmented start production is added internally)
 * @param startSymbol symbol index of the start nonterminal
 */
public record LalrInput(List<Symbol> symbols, List<Production> productions, int startSymbol) {
    public LalrInput {
        symbols = List.copyOf(symbols);
        productions = List.copyOf(productions);
    }
}
