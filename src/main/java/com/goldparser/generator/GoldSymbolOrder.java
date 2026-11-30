package com.goldparser.generator;

import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The symbol order of GOLD Parser Builder: end of file and error first, then noise, group starts and ends, plain
 * terminals and nonterminals, each kind sorted by name with {@link GoldCollation}. Renumbering the symbols
 * renumbers every table that mentions them, so this class translates the compiler's intermediate results.
 */
final class GoldSymbolOrder {
    private final List<Symbol> sorted;
    private final int[] newIndex;

    private GoldSymbolOrder(List<Symbol> sorted, int[] newIndex) {
        this.sorted = sorted;
        this.newIndex = newIndex;
    }

    /** @param symbols the symbols in declaration order; the index of each must equal its position */
    static GoldSymbolOrder of(List<Symbol> symbols) {
        List<Symbol> order = new ArrayList<>(symbols);
        order.sort(Comparator.<Symbol>comparingInt(s -> rank(s.kind()))
                .thenComparing(Symbol::name, GoldCollation.INSTANCE));
        int[] map = new int[symbols.size()];
        List<Symbol> renumbered = new ArrayList<>(symbols.size());
        for (int i = 0; i < order.size(); i++) {
            Symbol s = order.get(i);
            map[s.index()] = i;
            renumbered.add(Symbol.create(i, s.name(), s.kind()));
        }
        return new GoldSymbolOrder(renumbered, map);
    }

    private static int rank(SymbolKind kind) {
        return switch (kind) {
            case END_OF_FILE -> 0;
            case ERROR -> 1;
            case NOISE -> 2;
            case GROUP_START, GROUP_END, COMMENT_LINE -> 3;
            case TERMINAL -> 4;
            case NON_TERMINAL -> 5;
        };
    }

    List<Symbol> symbols() {
        return sorted;
    }

    int map(int oldIndex) {
        return oldIndex < 0 ? oldIndex : newIndex[oldIndex];
    }

    List<LexicalPattern> patterns(List<LexicalPattern> in) {
        List<LexicalPattern> out = new ArrayList<>(in.size());
        for (LexicalPattern p : in) {
            out.add(new LexicalPattern(map(p.symbolIndex()), p.name(), p.regex()));
        }
        return out;
    }

    List<Production> productions(List<Production> in) {
        List<Production> out = new ArrayList<>(in.size());
        for (Production p : in) {
            out.add(new Production(p.index(), map(p.head()), p.body().stream().map(this::map).toList()));
        }
        return out;
    }

    List<LexicalGroup> groups(List<LexicalGroup> in) {
        List<LexicalGroup> out = new ArrayList<>(in.size());
        for (LexicalGroup g : in) {
            out.add(new LexicalGroup(g.name(), map(g.containerSymbol()), map(g.startSymbol()), map(g.endSymbol()),
                    g.advance(), g.ending(), g.nesting()));
        }
        return out;
    }
}
