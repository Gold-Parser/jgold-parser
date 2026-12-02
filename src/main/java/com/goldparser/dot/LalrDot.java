package com.goldparser.dot;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.Production;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Draws the LALR(1) state graph: shift and goto edges between states (goto dashed), and each reduction as a box
 * that shows the rule and its lookaheads.
 */
public final class LalrDot {
    private LalrDot() { }

    /**
     * @param grammar the compiled grammar
     * @return its LALR state graph as a DOT graph
     */
    public static String render(CompiledGrammar grammar) {
        DotGraph g = new DotGraph("LALR").graph("rankdir", "LR").nodeDefaults("shape", "circle");
        for (int s = 0; s < grammar.lalrStates().size(); s++) {
            g.node(state(s), "label", String.valueOf(s));
        }
        g.startsAt(state(grammar.initialLalrState()));
        for (int s = 0; s < grammar.lalrStates().size(); s++) {
            addEdges(g, grammar, s, grammar.lalrStates().get(s));
        }
        return g.render();
    }

    private static void addEdges(DotGraph g, CompiledGrammar grammar, int from, LalrState state) {
        Map<Integer, List<String>> shifts = new LinkedHashMap<>();   // target state -> symbols, one edge each
        Map<Integer, List<String>> gotos = new LinkedHashMap<>();
        Map<Integer, List<String>> reduces = new LinkedHashMap<>();  // production -> lookaheads
        for (LalrAction a : state.actions()) {
            String symbol = grammar.symbol(a.symbolId()).displayName();
            switch (a) {
                case LalrAction.Shift x -> shifts.computeIfAbsent(x.target(), k -> new ArrayList<>()).add(symbol);
                case LalrAction.Goto x -> gotos.computeIfAbsent(x.target(), k -> new ArrayList<>()).add(symbol);
                case LalrAction.Reduce x -> reduces.computeIfAbsent(x.target(), k -> new ArrayList<>()).add(symbol);
                case LalrAction.Accept x -> {
                    g.node(accept(from), "label", "accept", "shape", "box");
                    g.edge(state(from), accept(from), "label", symbol);
                }
            }
        }
        shifts.forEach((to, symbols) -> g.edge(state(from), state(to), "label", join(symbols)));
        gotos.forEach((to, symbols) -> g.edge(state(from), state(to), "label", join(symbols), "style", "dashed"));
        reduces.forEach((production, lookaheads) -> {
            String box = "r" + from + "_" + production;
            g.node(box, "shape", "box", "label",
                    "reduce " + describe(grammar, grammar.production(production)) + "\nlookahead: " + join(lookaheads));
            g.edge(state(from), box);
        });
    }

    private static String describe(CompiledGrammar grammar, Production p) {
        String body = p.isEmpty() ? "ε" : p.body().stream()
                .map(i -> grammar.symbol(i).displayName()).collect(Collectors.joining(" "));
        return grammar.symbol(p.head()).displayName() + " ::= " + body;
    }

    private static String join(List<String> symbols) {
        return String.join(" ", symbols);
    }

    private static String state(int s) {
        return "q" + s;
    }

    private static String accept(int s) {
        return "a" + s;
    }
}
