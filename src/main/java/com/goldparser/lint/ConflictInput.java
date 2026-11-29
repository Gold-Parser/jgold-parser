package com.goldparser.lint;

import com.goldparser.generator.Conflict;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.Production;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.TreeMap;

/**
 * Finds, for each LALR conflict, the shortest input that causes it.
 *
 * <p>The search walks the canonical LR(1) automaton (built lazily, cheapest path first, a non-terminal costing the
 * length of its shortest sentence) until it reaches a state that holds every competing action on the lookahead. The
 * path is a real viable prefix, so for the dangling else it finds {@code if Id then if Id then Id else} and not the
 * misleading {@code if Id then Id else}. A conflict that canonical LR(1) does not have (it comes from LALR merging
 * lookaheads) is explained with the shortest prefix that reaches its LALR state, and a note says so. The search
 * gives up after {@link #MAX_STATES} states, so a huge grammar cannot make {@code lint} run for long.
 */
final class ConflictInput {
    static final int MAX_STATES = 100_000;

    /**
     * @param input      the tokens up to and including the lookahead, or an empty text for an empty input
     * @param shiftItems the items that shift the lookahead (empty if unknown)
     * @param note       a remark about how far to trust the input, or {@code null}
     */
    record Result(String input, List<String> shiftItems, String note) { }

    private record Item(int prod, int dot) { }

    private record Entry(Item item, BitSet la) { }

    private static final class Node {
        final Map<Item, BitSet> kernel;
        final int cost;
        final Node parent;
        final int via;

        Node(Map<Item, BitSet> kernel, int cost, Node parent, int via) {
            this.kernel = kernel;
            this.cost = cost;
            this.parent = parent;
            this.via = via;
        }
    }

    private final GrammarFacts f;
    private final CompiledGrammar g;
    private final int n;
    private final int eof;
    private final int augProd;
    private final BitSet[] first;
    private final List<List<Integer>> byHead = new ArrayList<>();

    private ConflictInput(GrammarFacts f) {
        this.f = f;
        this.g = f.g;
        this.n = g.symbols().size();
        this.eof = g.symbols().stream().filter(s -> s.kind() == com.goldparser.model.SymbolKind.END_OF_FILE)
                .findFirst().orElseThrow().index();
        this.augProd = g.productions().size();
        for (int i = 0; i <= n; i++) {
            byHead.add(new ArrayList<>());
        }
        for (Production p : g.productions()) {
            byHead.get(p.head()).add(p.index());
        }
        first = new BitSet[n];
        for (int i = 0; i < n; i++) {
            first[i] = new BitSet(n);
            if (!g.symbol(i).isNonTerminal()) {
                first[i].set(i);
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Production p : g.productions()) {
                for (int s : p.body()) {
                    BitSet before = (BitSet) first[p.head()].clone();
                    first[p.head()].or(first[s]);
                    changed |= !before.equals(first[p.head()]);
                    if (!f.nullable(s)) {
                        break;
                    }
                }
            }
        }
    }

    /**
     * @param facts     facts about the grammar
     * @param conflicts the conflicts to explain
     * @return one result per conflict, in the same order
     */
    static List<Result> explain(GrammarFacts facts, List<Conflict> conflicts) {
        return new ConflictInput(facts).run(conflicts);
    }

    private List<Integer> body(int prod) {
        return prod == augProd ? List.of(g.startSymbolIndex()) : g.production(prod).body();
    }

    private BitSet firstOfRest(int prod, int from, BitSet la) {
        BitSet r = new BitSet(n);
        List<Integer> b = body(prod);
        for (int k = from; k < b.size(); k++) {
            r.or(first[b.get(k)]);
            if (!f.nullable(b.get(k))) {
                return r;
            }
        }
        r.or(la);
        return r;
    }

    private Map<Item, BitSet> closure(Map<Item, BitSet> kernel) {
        Map<Item, BitSet> out = new LinkedHashMap<>();
        Deque<Item> work = new ArrayDeque<>();
        kernel.forEach((i, b) -> {
            out.put(i, (BitSet) b.clone());
            work.add(i);
        });
        while (!work.isEmpty()) {
            Item it = work.poll();
            List<Integer> b = body(it.prod());
            if (it.dot() >= b.size() || !g.symbol(b.get(it.dot())).isNonTerminal()) {
                continue;
            }
            BitSet la = firstOfRest(it.prod(), it.dot() + 1, out.get(it));
            for (int q : byHead.get(b.get(it.dot()))) {
                Item ni = new Item(q, 0);
                BitSet have = out.get(ni);
                if (have == null) {
                    out.put(ni, (BitSet) la.clone());
                    work.add(ni);
                } else {
                    BitSet before = (BitSet) have.clone();
                    have.or(la);
                    if (!have.equals(before)) {
                        work.add(ni);
                    }
                }
            }
        }
        return out;
    }

    private List<Result> run(List<Conflict> conflicts) {
        Result[] results = new Result[conflicts.size()];
        int open = conflicts.size();
        boolean exhausted = false;
        if (open > 0) {
            Map<Item, BitSet> seed = new TreeMap<>(Comparator.comparingInt(Item::prod).thenComparingInt(Item::dot));
            BitSet eofSet = new BitSet(n);
            eofSet.set(eof);
            seed.put(new Item(augProd, 0), eofSet);
            PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingInt((Node x) -> x.cost));
            Map<List<Entry>, Integer> best = new HashMap<>();
            queue.add(new Node(seed, 0, null, -1));
            best.put(key(seed), 0);
            int popped = 0;
            exhausted = true;
            while (!queue.isEmpty() && open > 0) {
                Node node = queue.poll();
                if (best.get(key(node.kernel)) < node.cost) {
                    continue;
                }
                if (++popped > MAX_STATES) {
                    exhausted = false;
                    break;
                }
                Map<Item, BitSet> clos = closure(node.kernel);
                for (int c = 0; c < results.length; c++) {
                    if (results[c] == null) {
                        Result r = match(conflicts.get(c), clos, node);
                        if (r != null) {
                            results[c] = r;
                            open--;
                        }
                    }
                }
                Map<Integer, Map<Item, BitSet>> next = new TreeMap<>();
                clos.forEach((it, la) -> {
                    List<Integer> b = body(it.prod());
                    if (it.dot() < b.size()) {
                        int x = b.get(it.dot());
                        if (f.productive(x)) {
                            next.computeIfAbsent(x, k -> new TreeMap<>(
                                    Comparator.comparingInt(Item::prod).thenComparingInt(Item::dot)))
                                    .put(new Item(it.prod(), it.dot() + 1), la);
                        }
                    }
                });
                for (var e : next.entrySet()) {
                    int cost = node.cost + f.yield.get(e.getKey()).size();
                    List<Entry> k = key(e.getValue());
                    Integer old = best.get(k);
                    if (old == null || cost < old) {
                        best.put(k, cost);
                        queue.add(new Node(e.getValue(), cost, node, e.getKey()));
                    }
                }
            }
        }
        List<Result> out = new ArrayList<>();
        int[] lalr = null;
        for (int c = 0; c < results.length; c++) {
            if (results[c] == null) {
                if (lalr == null) {
                    lalr = lalrParents();
                }
                results[c] = fallback(conflicts.get(c), lalr, exhausted);
            }
            out.add(results[c]);
        }
        return out;
    }

    private static List<Entry> key(Map<Item, BitSet> kernel) {
        List<Entry> k = new ArrayList<>();
        kernel.forEach((i, b) -> k.add(new Entry(i, b)));
        return k;
    }

    /** Does this LR(1) state hold every action of the conflict on its lookahead? */
    private Result match(Conflict c, Map<Item, BitSet> clos, Node node) {
        int a = c.lookahead().index();
        List<String> shifts = new ArrayList<>();
        for (LalrAction act : c.candidates()) {
            boolean ok = false;
            for (var e : clos.entrySet()) {
                List<Integer> b = body(e.getKey().prod());
                int dot = e.getKey().dot();
                switch (act) {
                    case LalrAction.Shift s -> {
                        if (dot < b.size() && b.get(dot) == a) {
                            ok = true;
                            if (e.getKey().prod() != augProd) {
                                shifts.add(f.show(g.production(e.getKey().prod()), dot));
                            }
                        }
                    }
                    case LalrAction.Reduce r -> ok |= dot == b.size() && e.getKey().prod() == r.target()
                            && e.getValue().get(a);
                    case LalrAction.Accept x -> ok |= dot == b.size() && e.getKey().prod() == augProd
                            && e.getValue().get(a);
                    default -> { }
                }
            }
            if (!ok) {
                return null;
            }
        }
        List<Integer> symbols = new ArrayList<>();
        for (Node x = node; x.parent != null; x = x.parent) {
            symbols.add(0, x.via);
        }
        return new Result(inputOf(symbols, a), shifts, null);
    }

    private String inputOf(List<Integer> symbols, int lookahead) {
        List<Integer> tokens = f.sentence(symbols);
        if (tokens == null) {
            tokens = new ArrayList<>();
        }
        tokens = new ArrayList<>(tokens);
        if (lookahead != eof) {
            tokens.add(lookahead);
        }
        return tokens.isEmpty() ? "(empty input)" : f.show(tokens);
    }

    // ----- fallback: the shortest prefix reaching the LALR state -------------------------------------------------

    /** Dijkstra over the LALR table; returns for each state {@code parentState, viaSymbol} (parent -2 = unreached). */
    private int[] lalrParents() {
        List<LalrState> states = g.lalrStates();
        int[] dist = new int[states.size()];
        int[] parent = new int[states.size() * 2];
        java.util.Arrays.fill(dist, Integer.MAX_VALUE);
        for (int i = 0; i < states.size(); i++) {
            parent[2 * i] = -2;
        }
        int start = g.initialLalrState();
        dist[start] = 0;
        parent[2 * start] = -1;
        PriorityQueue<int[]> queue = new PriorityQueue<>(Comparator.comparingInt((int[] x) -> x[1]));
        queue.add(new int[] {start, 0});
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            if (cur[1] > dist[cur[0]]) {
                continue;
            }
            for (LalrAction act : states.get(cur[0]).actions()) {
                if (!(act instanceof LalrAction.Shift || act instanceof LalrAction.Goto) || !f.productive(act.symbolId())) {
                    continue;
                }
                int cost = cur[1] + f.yield.get(act.symbolId()).size();
                if (cost < dist[act.target()]) {
                    dist[act.target()] = cost;
                    parent[2 * act.target()] = cur[0];
                    parent[2 * act.target() + 1] = act.symbolId();
                    queue.add(new int[] {act.target(), cost});
                }
            }
        }
        return parent;
    }

    private Result fallback(Conflict c, int[] parent, boolean lalrOnly) {
        int state = c.state();
        if (state < 0 || state * 2 >= parent.length || parent[2 * state] == -2) {
            return new Result("", List.of(), null);
        }
        List<Integer> symbols = new ArrayList<>();
        for (int s = state; parent[2 * s] >= 0; s = parent[2 * s]) {
            symbols.add(0, parent[2 * s + 1]);
        }
        String note = lalrOnly
                ? "only LALR(1) reports this conflict (it merges lookaheads); canonical LR(1) accepts the grammar here"
                : "the search for an exact input was stopped early: this input reaches the conflict but may not be a "
                  + "valid sentence";
        return new Result(inputOf(symbols, c.lookahead().index()), List.of(), note);
    }
}
