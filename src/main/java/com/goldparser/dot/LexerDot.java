package com.goldparser.dot;

import com.goldparser.generator.LexerNfa;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;

/** Draws the lexer automata: the NFA the terminals are compiled to, and the DFA built from it. */
public final class LexerDot {
    private static final String ACCEPTING = "doublecircle";

    private LexerDot() { }

    /**
     * @param nfa the lexer's NFA
     * @return the NFA as a DOT graph: epsilon edges dashed, accepting states named by their terminal
     */
    public static String nfa(LexerNfa nfa) {
        DotGraph g = automaton("NFA");
        for (int s = 0; s < nfa.size(); s++) {
            int state = s;
            nfa.accept(s).ifPresentOrElse(
                    a -> g.node(id(state), "label", state + "\n" + a.name(), "shape", ACCEPTING),
                    () -> g.node(id(state), "label", String.valueOf(state)));
        }
        g.startsAt(id(nfa.start()));
        for (int s = 0; s < nfa.size(); s++) {
            for (LexerNfa.Edge e : nfa.edges(s)) {
                g.edge(id(s), id(e.to()), "label", CharSetLabel.of(e.set()));
            }
            for (int target : nfa.epsilons(s)) {
                g.edge(id(s), id(target), "label", "ε", "style", "dashed");
            }
        }
        return g.render();
    }

    /**
     * @param grammar the compiled grammar
     * @return its DFA as a DOT graph: start state marked, accepting states named by their terminal
     */
    public static String dfa(CompiledGrammar grammar) {
        DotGraph g = automaton("DFA");
        for (int s = 0; s < grammar.dfaStates().size(); s++) {
            DfaState state = grammar.dfaStates().get(s);
            if (state.accepting()) {
                g.node(id(s), "label", s + "\n" + grammar.symbol(state.acceptSymbol()).displayName(),
                        "shape", ACCEPTING);
            } else {
                g.node(id(s), "label", String.valueOf(s));
            }
        }
        g.startsAt(id(grammar.initialDfaState()));
        for (int s = 0; s < grammar.dfaStates().size(); s++) {
            for (DfaEdge e : grammar.dfaStates().get(s).edges()) {
                g.edge(id(s), id(e.target()), "label", CharSetLabel.of(grammar.charSet(e.charSetIndex())));
            }
        }
        return g.render();
    }

    private static DotGraph automaton(String name) {
        return new DotGraph(name).graph("rankdir", "LR").nodeDefaults("shape", "circle");
    }

    private static String id(int state) {
        return "s" + state;
    }
}
