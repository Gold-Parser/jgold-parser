package com.goldparser.generator;

import com.goldparser.grammar.RegexNode;
import com.goldparser.model.CharSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The non-deterministic automaton (Thompson construction) that recognises all terminals of a grammar. State 0 is
 * the start state; it reaches the fragment of every terminal by an epsilon edge. The automaton is the input of the
 * subset construction and can be inspected on its own, for example to draw it.
 */
public final class LexerNfa {
    /**
     * A transition on any character of a set.
     *
     * @param set the characters that take the transition
     * @param to  the target state
     */
    public record Edge(CharSet set, int to) { }

    /**
     * The terminal a final state accepts.
     *
     * @param symbol  symbol table index of the terminal
     * @param name    terminal name
     * @param literal whether the terminal is a fixed string (keywords win over patterns)
     */
    public record Accept(int symbol, String name, boolean literal) { }

    private final List<List<Edge>> edges = new ArrayList<>();
    private final List<List<Integer>> epsilons = new ArrayList<>();
    private final Map<Integer, Accept> accepts = new HashMap<>();
    private final List<Integer> owners = new ArrayList<>();   // per state: the terminal whose pattern created it
    private final boolean caseSensitive;
    private int currentOwner = -1;

    private LexerNfa(boolean caseSensitive) {
        this.caseSensitive = caseSensitive;
    }

    /**
     * @param patterns      the terminals to recognise
     * @param caseSensitive whether literals are matched case-sensitively
     * @return the automaton for all {@code patterns}
     */
    public static LexerNfa build(List<LexicalPattern> patterns, boolean caseSensitive) {
        LexerNfa nfa = new LexerNfa(caseSensitive);
        int start = nfa.state();
        for (LexicalPattern p : patterns) {
            nfa.currentOwner = p.symbolIndex();
            int[] f = nfa.fragment(p.regex());
            nfa.epsilon(start, f[0]);
            nfa.accepts.put(f[1], new Accept(p.symbolIndex(), p.name(), p.regex().isLiteral()));
        }
        return nfa;
    }

    /** @return the start state */
    public int start() {
        return 0;
    }

    /** @return the number of states */
    public int size() {
        return edges.size();
    }

    /** @return the character transitions leaving {@code state} */
    public List<Edge> edges(int state) {
        return edges.get(state);
    }

    /** @return the targets of the epsilon transitions leaving {@code state} */
    public List<Integer> epsilons(int state) {
        return epsilons.get(state);
    }

    /** @return the terminal {@code state} accepts, if it is a final state */
    public Optional<Accept> accept(int state) {
        return Optional.ofNullable(accepts.get(state));
    }

    /** @return the symbol index of the terminal whose pattern created {@code state}, or -1 for the start state */
    public int owner(int state) {
        return owners.get(state);
    }

    /** @return {@code seed} plus every state reachable from it by epsilon transitions */
    public BitSet closure(BitSet seed) {
        BitSet result = (BitSet) seed.clone();
        Deque<Integer> work = new ArrayDeque<>();
        for (int s = seed.nextSetBit(0); s >= 0; s = seed.nextSetBit(s + 1)) {
            work.add(s);
        }
        while (!work.isEmpty()) {
            int s = work.poll();
            for (int t : epsilons.get(s)) {
                if (!result.get(t)) {
                    result.set(t);
                    work.add(t);
                }
            }
        }
        return result;
    }

    private int state() {
        edges.add(new ArrayList<>());
        epsilons.add(new ArrayList<>());
        owners.add(currentOwner);
        return edges.size() - 1;
    }

    private void edge(int from, CharSet set, int to) {
        edges.get(from).add(new Edge(set, to));
    }

    private void epsilon(int from, int to) {
        epsilons.get(from).add(to);
    }

    private int[] fragment(RegexNode node) {
        if (node instanceof RegexNode.Literal l) {
            int start = state();
            int cur = start;
            for (int i = 0; i < l.text().length(); i++) {
                int next = state();
                CharSet cs = CharSet.ofChar(l.text().charAt(i));
                edge(cur, caseSensitive ? cs : cs.withCaseVariants(), next);
                cur = next;
            }
            return new int[] {start, cur};
        }
        if (node instanceof RegexNode.Chars c) {
            int s = state();
            int e = state();
            edge(s, c.set(), e);
            return new int[] {s, e};
        }
        if (node instanceof RegexNode.Sequence q) {
            if (q.parts().isEmpty()) {
                int s = state();
                return new int[] {s, s};
            }
            int[] first = fragment(q.parts().get(0));
            int end = first[1];
            for (int i = 1; i < q.parts().size(); i++) {
                int[] f = fragment(q.parts().get(i));
                epsilon(end, f[0]);
                end = f[1];
            }
            return new int[] {first[0], end};
        }
        int s = state();
        int e = state();
        if (node instanceof RegexNode.Alternation a) {
            for (RegexNode o : a.options()) {
                int[] f = fragment(o);
                epsilon(s, f[0]);
                epsilon(f[1], e);
            }
        } else if (node instanceof RegexNode.ZeroOrMore z) {
            int[] f = fragment(z.inner());
            epsilon(s, f[0]);
            epsilon(s, e);
            epsilon(f[1], f[0]);
            epsilon(f[1], e);
        } else if (node instanceof RegexNode.OneOrMore p) {
            int[] f = fragment(p.inner());
            epsilon(s, f[0]);
            epsilon(f[1], f[0]);
            epsilon(f[1], e);
        } else {
            int[] f = fragment(((RegexNode.ZeroOrOne) node).inner());
            epsilon(s, f[0]);
            epsilon(s, e);
            epsilon(f[1], e);
        }
        return new int[] {s, e};
    }
}
