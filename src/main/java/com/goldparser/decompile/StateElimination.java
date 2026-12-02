package com.goldparser.decompile;

import com.goldparser.generator.DfaTables;
import com.goldparser.grammar.RegexNode;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Set;

/**
 * Turns a DFA into a regular expression by state elimination. The accepting states of the DFA (whatever symbol
 * they accept) are the end of the language.
 */
public final class StateElimination {
    private final RegexAlgebra algebra;
    private final int maxNodes;

    /**
     * @param algebra  builds the expressions
     * @param maxNodes largest expression to build; a bigger one is abandoned, because state elimination can blow up
     */
    public StateElimination(RegexAlgebra algebra, int maxNodes) {
        this.algebra = algebra;
        this.maxNodes = maxNodes;
    }

    /**
     * @param dfa a DFA
     * @return an expression for the texts that lead from the initial state to an accepting state; empty if there are
     *         none, if only the empty text does, or if the expression would be too big
     */
    public Optional<RegexNode> toRegex(DfaTables dfa) {
        int n = dfa.states().size();
        int start = n;
        int end = n + 1;
        List<Map<Integer, RegexNode>> out = new ArrayList<>();
        List<Set<Integer>> in = new ArrayList<>();
        for (int i = 0; i < n + 2; i++) {
            out.add(new TreeMap<>());
            in.add(new TreeSet<>());
        }
        addEdge(out, in, start, dfa.initialState(), RegexAlgebra.EPSILON);
        for (int s = 0; s < n; s++) {
            DfaState state = dfa.states().get(s);
            for (DfaEdge e : state.edges()) {
                addEdge(out, in, s, e.target(), algebra.chars(dfa.charSets().get(e.charSetIndex())));
            }
            if (state.accepting()) {
                addEdge(out, in, s, end, RegexAlgebra.EPSILON);
            }
        }
        Set<Integer> remaining = new TreeSet<>();
        for (int s = 0; s < n; s++) {
            remaining.add(s);
        }
        while (!remaining.isEmpty()) {
            int k = cheapest(remaining, out, in);
            remaining.remove(k);
            if (!eliminate(k, out, in)) {
                return Optional.empty();
            }
        }
        RegexNode result = out.get(start).get(end);
        return result == null || RegexAlgebra.isEpsilon(result) ? Optional.empty() : Optional.of(result);
    }

    /** @return the state whose removal adds the fewest new edges */
    private static int cheapest(Set<Integer> remaining, List<Map<Integer, RegexNode>> out, List<Set<Integer>> in) {
        int best = -1;
        long bestCost = Long.MAX_VALUE;
        for (int k : remaining) {
            long cost = (long) in.get(k).size() * out.get(k).size();
            if (cost < bestCost) {
                bestCost = cost;
                best = k;
            }
        }
        return best;
    }

    private boolean eliminate(int k, List<Map<Integer, RegexNode>> out, List<Set<Integer>> in) {
        RegexNode loop = out.get(k).get(k);
        RegexNode loopStar = loop == null ? RegexAlgebra.EPSILON : algebra.star(loop);
        for (int from : new ArrayList<>(in.get(k))) {
            if (from == k) {
                continue;
            }
            RegexNode head = algebra.concat(out.get(from).get(k), loopStar);
            for (int to : new ArrayList<>(out.get(k).keySet())) {
                if (to == k) {
                    continue;
                }
                RegexNode path = algebra.concat(head, out.get(k).get(to));
                if (RegexAlgebra.size(path) > maxNodes) {
                    return false;
                }
                addEdge(out, in, from, to, path);
            }
        }
        for (int from : in.get(k)) {
            out.get(from).remove(k);
        }
        for (int to : out.get(k).keySet()) {
            in.get(to).remove(k);
        }
        out.get(k).clear();
        in.get(k).clear();
        return true;
    }

    private void addEdge(List<Map<Integer, RegexNode>> out, List<Set<Integer>> in, int from, int to,
                         RegexNode label) {
        RegexNode old = out.get(from).get(to);
        out.get(from).put(to, old == null ? label : algebra.union(old, label));
        in.get(to).add(from);
    }
}
