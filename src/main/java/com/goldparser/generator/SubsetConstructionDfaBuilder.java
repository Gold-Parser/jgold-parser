package com.goldparser.generator;

import com.goldparser.grammar.RegexNode;
import com.goldparser.model.CharSet;
import com.goldparser.model.DfaState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Thompson construction followed by subset construction over alphabet equivalence classes.
 *
 * <p>When several terminals accept the same text, terminals that are pure literals (keywords) win over pattern
 * terminals; remaining ties go to the terminal declared first, with a warning.
 */
public final class SubsetConstructionDfaBuilder implements DfaTableBuilder {
    private final boolean goldOrder;

    /** Creates a builder that numbers states breadth first, in the order of the lowest edge target. */
    public SubsetConstructionDfaBuilder() {
        this(false);
    }

    /**
     * @param goldOrder {@code true}: number the states and character sets like GOLD Parser Builder: depth first,
     *                  following the edges of each state in the order of the terminals they lead to (see
     *                  {@link #build})
     */
    public SubsetConstructionDfaBuilder(boolean goldOrder) {
        this.goldOrder = goldOrder;
    }

    private record Edge(CharSet set, int to) { }

    private record Accept(int symbol, String name, boolean literal) { }

    /** Mutable NFA used only during construction. */
    private static final class Nfa {
        final List<List<Edge>> edges = new ArrayList<>();
        final List<List<Integer>> eps = new ArrayList<>();
        final Map<Integer, Accept> accepts = new HashMap<>();
        final boolean caseSensitive;
        final List<Integer> owners = new ArrayList<>();   // per state: the terminal whose pattern created it
        int currentOwner = -1;

        Nfa(boolean caseSensitive) {
            this.caseSensitive = caseSensitive;
        }

        int state() {
            edges.add(new ArrayList<>());
            eps.add(new ArrayList<>());
            owners.add(currentOwner);
            return edges.size() - 1;
        }

        void edge(int from, CharSet set, int to) {
            edges.get(from).add(new Edge(set, to));
        }

        void epsilon(int from, int to) {
            eps.get(from).add(to);
        }

        int[] fragment(RegexNode node) {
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

        BitSet closure(BitSet seed) {
            BitSet result = (BitSet) seed.clone();
            Deque<Integer> work = new ArrayDeque<>();
            for (int s = seed.nextSetBit(0); s >= 0; s = seed.nextSetBit(s + 1)) {
                work.add(s);
            }
            while (!work.isEmpty()) {
                int s = work.poll();
                for (int t : eps.get(s)) {
                    if (!result.get(t)) {
                        result.set(t);
                        work.add(t);
                    }
                }
            }
            return result;
        }
    }

    @Override
    public DfaTables build(List<LexicalPattern> patterns, boolean caseSensitive, GenerationListener listener) {
        Nfa nfa = new Nfa(caseSensitive);
        int start = nfa.state();
        for (LexicalPattern p : patterns) {
            nfa.currentOwner = p.symbolIndex();
            int[] f = nfa.fragment(p.regex());
            nfa.epsilon(start, f[0]);
            nfa.accepts.put(f[1], new Accept(p.symbolIndex(), p.name(), p.regex().isLiteral()));
        }

        // Alphabet equivalence classes
        TreeSet<Integer> boundaries = new TreeSet<>();
        boundaries.add(0);
        boundaries.add(CharSet.MAX_CHAR + 1);
        for (List<Edge> es : nfa.edges) {
            for (Edge e : es) {
                for (CharSet.Range r : e.set().ranges()) {
                    boundaries.add(r.lo());
                    boundaries.add(r.hi() + 1);
                }
            }
        }
        int[] bounds = boundaries.stream().mapToInt(Integer::intValue).toArray();
        int classCount = bounds.length - 1;

        if (goldOrder) {
            return buildGoldOrder(nfa, start, bounds, listener);
        }
        List<BitSet> dfaSets = new ArrayList<>();
        Map<BitSet, Integer> ids = new HashMap<>();
        BitSet init = new BitSet();
        init.set(start);
        init = nfa.closure(init);
        dfaSets.add(init);
        ids.put(init, 0);

        List<CharSet> charSets = new ArrayList<>();
        Map<CharSet, Integer> charSetIds = new HashMap<>();
        List<DfaState> states = new ArrayList<>();
        Set<String> warned = new HashSet<>();

        for (int d = 0; d < dfaSets.size(); d++) {
            BitSet current = dfaSets.get(d);
            int[] trans = new int[classCount];
            java.util.Arrays.fill(trans, -1);
            for (int ci = 0; ci < classCount; ci++) {
                int rep = bounds[ci];
                BitSet next = new BitSet();
                for (int s = current.nextSetBit(0); s >= 0; s = current.nextSetBit(s + 1)) {
                    for (Edge e : nfa.edges.get(s)) {
                        if (e.set().contains(rep)) {
                            next.set(e.to());
                        }
                    }
                }
                if (next.isEmpty()) {
                    continue;
                }
                next = nfa.closure(next);
                Integer id = ids.get(next);
                if (id == null) {
                    id = dfaSets.size();
                    ids.put(next, id);
                    dfaSets.add(next);
                }
                trans[ci] = id;
            }

            Map<Integer, List<CharSet.Range>> byTarget = new TreeMap<>();
            for (int ci = 0; ci < classCount; ci++) {
                if (trans[ci] >= 0) {
                    byTarget.computeIfAbsent(trans[ci], k -> new ArrayList<>())
                            .add(new CharSet.Range(bounds[ci], bounds[ci + 1] - 1));
                }
            }
            DfaState.Builder sb = DfaState.builder().accept(resolveAccept(nfa, current, warned, listener));
            for (Map.Entry<Integer, List<CharSet.Range>> en : byTarget.entrySet()) {
                CharSet cs = new CharSet(en.getValue());
                Integer csId = charSetIds.get(cs);
                if (csId == null) {
                    csId = charSets.size();
                    charSets.add(cs);
                    charSetIds.put(cs, csId);
                }
                sb.edge(csId, en.getKey());
            }
            states.add(sb.build());
        }
        return new DfaTables(charSets, states, 0);
    }

    /** One edge of a DFA state while the GOLD-ordered tables are built. */
    private record GoldEdge(CharSet set, BitSet target, boolean shared, int owner, int firstNfaState) { }

    /**
     * Builds the same automaton as {@link #build} but numbers it the way GOLD Parser Builder does. States are
     * numbered depth first: a state's first edge is followed down to its last state before the next edge. The edges
     * of a state come in this order: those whose target belongs to one terminal alone, then those that several
     * terminals, or several parts of one pattern, can start (the first character of {@code <}, {@code <=}, {@code <>}, or of a keyword that is also an
     * identifier); within each group by the terminal's symbol index, then by where the pattern first mentions the
     * character. Character sets are numbered when the first state that uses them is reached.
     */
    private DfaTables buildGoldOrder(Nfa nfa, int start, int[] bounds, GenerationListener listener) {
        List<BitSet> sets = new ArrayList<>();
        Map<BitSet, Integer> ids = new HashMap<>();
        List<Integer> accepts = new ArrayList<>();
        List<List<GoldEdge>> edges = new ArrayList<>();
        List<List<Integer>> targets = new ArrayList<>();
        Set<String> warned = new HashSet<>();

        BitSet init = new BitSet();
        init.set(start);
        visit(nfa.closure(init), nfa, bounds, sets, ids, accepts, edges, targets, warned, listener);

        List<CharSet> charSets = new ArrayList<>();
        Map<CharSet, Integer> charSetIds = new HashMap<>();
        List<DfaState> states = new ArrayList<>();
        for (int d = 0; d < sets.size(); d++) {
            DfaState.Builder sb = DfaState.builder().accept(accepts.get(d));
            for (int i = 0; i < edges.get(d).size(); i++) {
                CharSet cs = edges.get(d).get(i).set();
                Integer csId = charSetIds.get(cs);
                if (csId == null) {
                    csId = charSets.size();
                    charSets.add(cs);
                    charSetIds.put(cs, csId);
                }
                sb.edge(csId, targets.get(d).get(i));
            }
            states.add(sb.build());
        }
        return new DfaTables(charSets, states, 0);
    }

    private int visit(BitSet current, Nfa nfa, int[] bounds, List<BitSet> sets, Map<BitSet, Integer> ids,
                      List<Integer> accepts, List<List<GoldEdge>> edges, List<List<Integer>> targets,
                      Set<String> warned, GenerationListener listener) {
        int id = sets.size();
        sets.add(current);
        ids.put(current, id);
        accepts.add(resolveAccept(nfa, current, warned, listener));
        List<GoldEdge> mine = new ArrayList<>();
        List<Integer> mineTargets = new ArrayList<>();
        edges.add(mine);
        targets.add(mineTargets);

        Map<BitSet, List<CharSet.Range>> byTarget = new HashMap<>();
        Map<BitSet, Integer> kernelMin = new HashMap<>();
        Set<BitSet> overlapping = new HashSet<>();
        for (int ci = 0; ci + 1 < bounds.length; ci++) {
            BitSet next = new BitSet();
            int matching = 0;
            for (int s = current.nextSetBit(0); s >= 0; s = current.nextSetBit(s + 1)) {
                for (Edge e : nfa.edges.get(s)) {
                    if (e.set().contains(bounds[ci])) {
                        next.set(e.to());
                        matching++;
                    }
                }
            }
            if (!next.isEmpty()) {
                BitSet closed = nfa.closure(next);
                if (matching > 1) {
                    overlapping.add(closed);
                }
                byTarget.computeIfAbsent(closed, k -> new ArrayList<>())
                        .add(new CharSet.Range(bounds[ci], bounds[ci + 1] - 1));
                kernelMin.merge(closed, next.nextSetBit(0), Math::min);
            }
        }
        List<GoldEdge> ordered = new ArrayList<>();
        for (Map.Entry<BitSet, List<CharSet.Range>> en : byTarget.entrySet()) {
            BitSet target = en.getKey();
            TreeSet<Integer> owners = new TreeSet<>();
            for (int s = target.nextSetBit(0); s >= 0; s = target.nextSetBit(s + 1)) {
                if (nfa.owners.get(s) >= 0) {
                    owners.add(nfa.owners.get(s));
                }
            }
            ordered.add(new GoldEdge(new CharSet(en.getValue()), target, owners.size() > 1 || overlapping.contains(target),
                    owners.isEmpty() ? Integer.MAX_VALUE : owners.last(), kernelMin.get(target)));
        }
        ordered.sort(Comparator.comparing(GoldEdge::shared).thenComparingInt(GoldEdge::owner)
                .thenComparingInt(e -> e.shared() ? e.set().ranges().get(0).lo() : e.firstNfaState()));
        for (GoldEdge e : ordered) {
            mine.add(e);
            Integer target = ids.get(e.target());
            if (target == null) {
                target = visit(e.target(), nfa, bounds, sets, ids, accepts, edges, targets, warned, listener);
            }
            mineTargets.add(target);
        }
        return id;
    }

    private int resolveAccept(Nfa nfa, BitSet set, Set<String> warned, GenerationListener listener) {
        List<Accept> candidates = new ArrayList<>();
        for (int s = set.nextSetBit(0); s >= 0; s = set.nextSetBit(s + 1)) {
            Accept a = nfa.accepts.get(s);
            if (a != null) {
                candidates.add(a);
            }
        }
        if (candidates.isEmpty()) {
            return DfaState.NO_ACCEPT;
        }
        List<Accept> pool = candidates.stream().filter(Accept::literal).toList();
        if (pool.isEmpty()) {
            pool = candidates;
        }
        Accept winner = pool.stream().min(Comparator.comparingInt(Accept::symbol)).orElseThrow();
        if (pool.stream().map(Accept::symbol).distinct().count() > 1) {
            String key = pool.stream().map(Accept::name).sorted().toList().toString();
            if (warned.add(key)) {
                listener.warning("Lexical ambiguity: terminals " + key + " can match the same text; '"
                        + winner.name() + "' (declared first) takes priority");
            }
        }
        return winner.symbol();
    }
}
