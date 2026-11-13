package com.goldparser.cli;

import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.stream.Collectors;

/** Renders a {@link CompiledGrammar} as human-readable text. */
public final class GrammarDumper {
    private static final int MAX_RANGES_SHOWN = 12;

    /**
     * @param g a compiled grammar
     * @return the text dump
     */
    public String dump(CompiledGrammar g) {
        StringBuilder sb = new StringBuilder();
        var p = g.properties();
        sb.append("Name:           ").append(p.name()).append('\n')
          .append("Version:        ").append(p.version()).append('\n')
          .append("Author:         ").append(p.author()).append('\n')
          .append("About:          ").append(p.about().replace("\n", " ")).append('\n')
          .append("Case sensitive: ").append(p.caseSensitive()).append('\n')
          .append("Start symbol:   ").append(g.symbol(g.startSymbolIndex()).displayName()).append('\n')
          .append("Initial states: DFA ").append(g.initialDfaState()).append(", LALR ").append(g.initialLalrState())
          .append('\n');

        sb.append("\nSymbols (").append(g.symbols().size()).append(")\n");
        for (Symbol s : g.symbols()) {
            sb.append(String.format("  %3d  %-14s %s%n", s.index(), s.kind(), s.displayName()));
        }

        sb.append("\nCharacter sets (").append(g.charSets().size()).append(")\n");
        for (int i = 0; i < g.charSets().size(); i++) {
            sb.append(String.format("  %3d  %s%n", i, describe(g.charSet(i))));
        }

        sb.append("\nProductions (").append(g.productions().size()).append(")\n");
        for (Production pr : g.productions()) {
            sb.append(String.format("  %3d  %s%n", pr.index(), g.format(pr)));
        }

        sb.append("\nDFA states (").append(g.dfaStates().size()).append(")\n");
        for (int i = 0; i < g.dfaStates().size(); i++) {
            DfaState d = g.dfaState(i);
            sb.append(String.format("  %3d%s%n", i, d.accepting() ? "  accepts " + g.symbol(d.acceptSymbol()).displayName() : ""));
            for (DfaEdge e : d.edges()) {
                sb.append("         ").append(describe(g.charSet(e.charSetIndex()))).append(" -> ").append(e.target()).append('\n');
            }
        }

        sb.append("\nLALR states (").append(g.lalrStates().size()).append(")\n");
        for (int i = 0; i < g.lalrStates().size(); i++) {
            LalrState s = g.lalrState(i);
            sb.append(String.format("  %3d%n", i));
            for (LalrAction a : s.actions()) {
                sb.append(String.format("         %-14s %-7s %s%n", g.symbol(a.symbolId()).displayName(),
                        a.type(), target(g, a)));
            }
        }

        if (!g.groups().isEmpty()) {
            sb.append("\nLexical groups (").append(g.groups().size()).append(")\n");
            for (LexicalGroup lg : g.groups()) {
                sb.append("  ").append(lg.name()).append(": start ").append(g.symbol(lg.startSymbol()).displayName())
                  .append(", end ").append(lg.endSymbol() < 0 ? "(end of line)" : g.symbol(lg.endSymbol()).displayName())
                  .append(", ").append(lg.advance()).append(", ").append(lg.ending()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String target(CompiledGrammar g, LalrAction a) {
        return switch (a) {
            case LalrAction.Shift s -> "state " + s.target();
            case LalrAction.Goto s -> "state " + s.target();
            case LalrAction.Reduce r -> g.format(g.production(r.target()));
            case LalrAction.Accept x -> "";
        };
    }

    private static String describe(CharSet set) {
        if (set.isEmpty()) {
            return "[]";
        }
        var ranges = set.ranges();
        String shown = ranges.stream().limit(MAX_RANGES_SHOWN)
                .map(r -> r.lo() == r.hi() ? ch(r.lo()) : ch(r.lo()) + "-" + ch(r.hi()))
                .collect(Collectors.joining(" "));
        return "[" + shown + (ranges.size() > MAX_RANGES_SHOWN
                ? " ... +" + (ranges.size() - MAX_RANGES_SHOWN) + " more ranges" : "") + "]";
    }

    private static String ch(int c) {
        boolean plain = c > 0x20 && c < 0x7F && "-[]\\".indexOf(c) < 0;
        return plain ? String.valueOf((char) c) : String.format("U+%04X", c);
    }
}
