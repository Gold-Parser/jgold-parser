package com.goldparser.decompile;

import com.goldparser.generator.DfaMinimizer;
import com.goldparser.generator.DfaTables;
import com.goldparser.grammar.RegexNode;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Recovers a regular expression for every terminal that the lexer DFA of a compiled grammar accepts.
 *
 * <p>The expression of a terminal matches the texts that end in a state accepting it. A keyword such as {@code if}
 * ends in a state of its own, so the DFA says that an identifier is "any word except the keywords". To get the
 * short pattern a person would have written, the texts of keyword terminals (terminals that match one fixed text)
 * are added to a terminal's language when the DFA continues from the keyword exactly as it does from the
 * terminal's own texts. That is safe: a keyword has priority over a pattern that also matches it, so a lexer built
 * from the recovered patterns still gives the keyword.
 */
public final class LexerPatternExtractor {
    /** Largest expression (in nodes) tried for a terminal. */
    public static final int DEFAULT_MAX_NODES = 5000;
    private static final int KEYWORD_PROBE_MAX_NODES = 64;

    /**
     * The outcome of {@link #extract}.
     *
     * @param patterns    expression per symbol index, for each symbol that could be recovered
     * @param unrecovered symbol indexes the DFA accepts but whose expression is too big or empty
     */
    public record Result(Map<Integer, RegexNode> patterns, List<Integer> unrecovered) { }

    private final DfaMinimizer minimizer = new DfaMinimizer();
    private final int maxNodes;

    /** An extractor with {@link #DEFAULT_MAX_NODES}. */
    public LexerPatternExtractor() {
        this(DEFAULT_MAX_NODES);
    }

    /** @param maxNodes largest expression to build for one terminal */
    public LexerPatternExtractor(int maxNodes) {
        this.maxNodes = maxNodes;
    }

    /**
     * @param grammar a compiled grammar
     * @return the expressions of the terminals its DFA accepts
     */
    public Result extract(CompiledGrammar grammar) {
        Run run = new Run(grammar);
        return run.extract();
    }

    /** The state of one extraction. */
    private final class Run {
        private final DfaTables dfa;
        private final RegexAlgebra algebra;
        private final List<List<Integer>> predecessors = new ArrayList<>();
        private final Map<Integer, BitSet> acceptingStates = new TreeMap<>();

        Run(CompiledGrammar grammar) {
            this.dfa = new DfaTables(grammar.charSets(), grammar.dfaStates(), grammar.initialDfaState());
            this.algebra = new RegexAlgebra(CaseSensitivity.of(grammar));
            int n = dfa.states().size();
            for (int s = 0; s < n; s++) {
                predecessors.add(new ArrayList<>());
            }
            for (int s = 0; s < n; s++) {
                DfaState state = dfa.states().get(s);
                for (DfaEdge e : state.edges()) {
                    predecessors.get(e.target()).add(s);
                }
                if (state.accepting()) {
                    acceptingStates.computeIfAbsent(state.acceptSymbol(), k -> new BitSet()).set(s);
                }
            }
        }

        Result extract() {
            Map<Integer, RegexNode> patterns = new TreeMap<>();
            Set<Integer> unrecovered = new TreeSet<>();
            BitSet keywordStates = new BitSet();
            for (Map.Entry<Integer, BitSet> e : acceptingStates.entrySet()) {
                Optional<RegexNode> probe = regex(e.getValue(), KEYWORD_PROBE_MAX_NODES);
                if (probe.isPresent() && probe.get().isLiteral()) {
                    patterns.put(e.getKey(), probe.get());
                    keywordStates.or(e.getValue());
                }
            }
            for (Map.Entry<Integer, BitSet> e : acceptingStates.entrySet()) {
                if (patterns.containsKey(e.getKey())) {
                    continue;
                }
                BitSet finals = withShadowedKeywords(e.getValue(), keywordStates);
                Optional<RegexNode> pattern = regex(finals, maxNodes);
                if (pattern.isPresent()) {
                    patterns.put(e.getKey(), pattern.get());
                } else {
                    unrecovered.add(e.getKey());
                }
            }
            return new Result(patterns, List.copyOf(unrecovered));
        }

        private Optional<RegexNode> regex(BitSet finals, int limit) {
            DfaTables view = minimizer.minimize(view(finals));
            return new StateElimination(algebra, limit).toRegex(view);
        }

        /**
         * @return {@code own} plus the keyword states that the DFA leaves the way it leaves a state of {@code own}
         *         that goes on (an identifier's loop, not the end of a token): those are keywords the pattern of the
         *         terminal would have matched too
         */
        private BitSet withShadowedKeywords(BitSet own, BitSet keywords) {
            BitSet candidates = (BitSet) keywords.clone();
            candidates.andNot(own);
            while (!candidates.isEmpty()) {
                BitSet finals = (BitSet) own.clone();
                finals.or(candidates);
                DfaTables view = view(finals);
                int[] block = minimizer.partition(view);
                BitSet ownBlocks = new BitSet();
                own.stream().filter(s -> !view.states().get(s).edges().isEmpty()).forEach(s -> ownBlocks.set(block[s]));
                BitSet kept = new BitSet();
                candidates.stream().filter(s -> ownBlocks.get(block[s])).forEach(kept::set);
                if (kept.equals(candidates)) {
                    break;
                }
                candidates = kept;
            }
            BitSet result = (BitSet) own.clone();
            result.or(candidates);
            return result;
        }

        /**
         * @return the DFA with only {@code finals} accepting, and only the transitions that can still lead to one;
         *         state numbers are unchanged
         */
        private DfaTables view(BitSet finals) {
            int n = dfa.states().size();
            boolean[] live = new boolean[n];
            Deque<Integer> queue = new ArrayDeque<>();
            finals.stream().forEach(s -> {
                live[s] = true;
                queue.add(s);
            });
            while (!queue.isEmpty()) {
                for (int p : predecessors.get(queue.poll())) {
                    if (!live[p]) {
                        live[p] = true;
                        queue.add(p);
                    }
                }
            }
            List<DfaState> states = new ArrayList<>(n);
            for (int s = 0; s < n; s++) {
                DfaState.Builder b = DfaState.builder();
                if (finals.get(s)) {
                    b.accept(0);
                }
                if (live[s]) {
                    for (DfaEdge e : dfa.states().get(s).edges()) {
                        if (live[e.target()]) {
                            b.edge(e.charSetIndex(), e.target());
                        }
                    }
                }
                states.add(b.build());
            }
            return new DfaTables(dfa.charSets(), states, dfa.initialState());
        }
    }
}
