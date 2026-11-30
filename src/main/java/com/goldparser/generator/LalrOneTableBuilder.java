package com.goldparser.generator;

import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * LALR(1) construction by the lookahead propagation algorithm (Aho/Sethi/Ullman, 4.7.5): build the LR(0)
 * automaton, determine spontaneous and propagated lookaheads of kernel items with a dummy lookahead, iterate to
 * a fixed point, then derive the action table from the LR(1) closure of each state's kernel.
 *
 * <p>Like GOLD, there is no explicit augmented rule in the output: the state reached by a goto on the start
 * symbol accepts on EOF.
 */
public final class LalrOneTableBuilder implements LalrTableBuilder {
    private final boolean goldOrder;

    /** Creates a builder that numbers states in the order the construction meets them. */
    public LalrOneTableBuilder() {
        this(false);
    }

    /**
     * @param goldOrder {@code true}: number the successors of each state in the order of their symbols, as GOLD
     *                  does (terminals first, then nonterminals, each by symbol index), not in the order of the
     *                  items that lead to them
     */
    public LalrOneTableBuilder(boolean goldOrder) {
        this.goldOrder = goldOrder;
    }

    private record Item(int prod, int dot) { }

    private static final class State {
        final List<Item> kernel;
        final Map<Item, Integer> kernelIndex = new HashMap<>();
        final Map<Integer, Integer> transitions = new TreeMap<>();
        BitSet[] lookaheads;

        State(List<Item> kernel) {
            this.kernel = kernel;
            for (int i = 0; i < kernel.size(); i++) {
                kernelIndex.put(kernel.get(i), i);
            }
        }
    }

    private static int goldRank(LalrAction a) {
        return a instanceof LalrAction.Accept ? 0 : a instanceof LalrAction.Shift ? 1
                : a instanceof LalrAction.Goto ? 2 : 3;
    }

    @Override
    public LalrTables build(LalrInput input, ConflictResolutionStrategy strategy, GenerationListener listener) {
        return new Run(input, strategy, listener, goldOrder).execute();
    }

    /** One table construction; holds all the working data. */
    private static final class Run {
        final LalrInput in;
        final ConflictResolutionStrategy strategy;
        final GenerationListener listener;
        final int symbolCount;
        final int augHead;
        final int hash;
        final int bits;
        final int eof;
        final List<Production> prods;
        final int augProd;
        final boolean[] isNonTerminal;
        final List<List<Integer>> byHead = new ArrayList<>();
        final BitSet[] first;
        final boolean[] nullable;
        final List<State> states = new ArrayList<>();
        final Map<List<Item>, Integer> stateIds = new HashMap<>();

        final boolean goldOrder;

        Run(LalrInput in, ConflictResolutionStrategy strategy, GenerationListener listener, boolean goldOrder) {
            this.goldOrder = goldOrder;
            this.in = in;
            this.strategy = strategy;
            this.listener = listener;
            this.symbolCount = in.symbols().size();
            this.augHead = symbolCount;
            this.hash = symbolCount + 1;
            this.bits = symbolCount + 2;
            this.eof = in.symbols().stream().filter(s -> s.kind() == SymbolKind.END_OF_FILE)
                    .findFirst().orElseThrow().index();
            this.prods = new ArrayList<>(in.productions());
            this.augProd = prods.size();
            prods.add(new Production(augProd, augHead, List.of(in.startSymbol())));
            this.isNonTerminal = new boolean[symbolCount + 1];
            for (Symbol s : in.symbols()) {
                isNonTerminal[s.index()] = s.isNonTerminal();
            }
            isNonTerminal[augHead] = true;
            for (int i = 0; i <= symbolCount; i++) {
                byHead.add(new ArrayList<>());
            }
            for (Production p : prods) {
                byHead.get(p.head()).add(p.index());
            }
            this.first = new BitSet[symbolCount + 1];
            this.nullable = new boolean[symbolCount + 1];
            computeFirst();
        }

        void computeFirst() {
            for (int i = 0; i <= symbolCount; i++) {
                first[i] = new BitSet(bits);
                if (!isNonTerminal[i]) {
                    first[i].set(i);
                }
            }
            boolean changed = true;
            while (changed) {
                changed = false;
                for (Production p : prods) {
                    BitSet f = first[p.head()];
                    boolean allNullable = true;
                    for (int s : p.body()) {
                        BitSet before = (BitSet) f.clone();
                        f.or(first[s]);
                        changed |= !f.equals(before);
                        if (!(isNonTerminal[s] && nullable[s])) {
                            allNullable = false;
                            break;
                        }
                    }
                    if (allNullable && !nullable[p.head()]) {
                        nullable[p.head()] = true;
                        changed = true;
                    }
                }
            }
        }

        /** FIRST(body[from..] lookahead). */
        BitSet firstOfSequence(Production p, int from, BitSet lookahead) {
            BitSet r = new BitSet(bits);
            for (int k = from; k < p.body().size(); k++) {
                int s = p.body().get(k);
                r.or(first[s]);
                if (!(isNonTerminal[s] && nullable[s])) {
                    return r;
                }
            }
            r.or(lookahead);
            return r;
        }

        int addState(List<Item> kernel) {
            Integer id = stateIds.get(kernel);
            if (id != null) {
                return id;
            }
            State st = new State(kernel);
            states.add(st);
            stateIds.put(kernel, states.size() - 1);
            return states.size() - 1;
        }

        List<Item> closure0(List<Item> kernel) {
            List<Item> out = new ArrayList<>(kernel);
            java.util.Set<Item> seen = new java.util.HashSet<>(kernel);
            for (int i = 0; i < out.size(); i++) {
                Item it = out.get(i);
                Production p = prods.get(it.prod());
                if (it.dot() < p.body().size()) {
                    int x = p.body().get(it.dot());
                    if (isNonTerminal[x]) {
                        for (int q : byHead.get(x)) {
                            Item ni = new Item(q, 0);
                            if (seen.add(ni)) {
                                out.add(ni);
                            }
                        }
                    }
                }
            }
            return out;
        }

        Map<Item, BitSet> closure1(Map<Item, BitSet> seed) {
            Map<Item, BitSet> clos = new LinkedHashMap<>();
            Deque<Item> work = new ArrayDeque<>();
            seed.forEach((it, bs) -> {
                clos.put(it, (BitSet) bs.clone());
                work.add(it);
            });
            while (!work.isEmpty()) {
                Item it = work.poll();
                Production p = prods.get(it.prod());
                if (it.dot() >= p.body().size()) {
                    continue;
                }
                int x = p.body().get(it.dot());
                if (!isNonTerminal[x]) {
                    continue;
                }
                BitSet f = firstOfSequence(p, it.dot() + 1, clos.get(it));
                for (int q : byHead.get(x)) {
                    Item ni = new Item(q, 0);
                    BitSet existing = clos.get(ni);
                    if (existing == null) {
                        clos.put(ni, (BitSet) f.clone());
                        work.add(ni);
                    } else {
                        BitSet before = (BitSet) existing.clone();
                        existing.or(f);
                        if (!existing.equals(before)) {
                            work.add(ni);
                        }
                    }
                }
            }
            return clos;
        }

        void buildLr0() {
            addState(List.of(new Item(augProd, 0)));
            for (int s = 0; s < states.size(); s++) {
                State st = states.get(s);
                Map<Integer, List<Item>> next = goldOrder ? new TreeMap<>() : new LinkedHashMap<>();
                for (Item it : closure0(st.kernel)) {
                    Production p = prods.get(it.prod());
                    if (it.dot() < p.body().size()) {
                        next.computeIfAbsent(p.body().get(it.dot()), k -> new ArrayList<>())
                                .add(new Item(it.prod(), it.dot() + 1));
                    }
                }
                for (Map.Entry<Integer, List<Item>> en : next.entrySet()) {
                    List<Item> kernel = en.getValue();
                    kernel.sort(Comparator.comparingInt(Item::prod).thenComparingInt(Item::dot));
                    st.transitions.put(en.getKey(), addState(kernel));
                }
            }
        }

        void computeLookaheads() {
            for (State st : states) {
                st.lookaheads = new BitSet[st.kernel.size()];
                for (int i = 0; i < st.lookaheads.length; i++) {
                    st.lookaheads[i] = new BitSet(bits);
                }
            }
            states.get(0).lookaheads[0].set(eof);
            List<List<List<int[]>>> propagation = new ArrayList<>();
            for (int s = 0; s < states.size(); s++) {
                State st = states.get(s);
                List<List<int[]>> perKernel = new ArrayList<>();
                for (int k = 0; k < st.kernel.size(); k++) {
                    List<int[]> targets = new ArrayList<>();
                    BitSet dummy = new BitSet(bits);
                    dummy.set(hash);
                    Map<Item, BitSet> seed = new LinkedHashMap<>();
                    seed.put(st.kernel.get(k), dummy);
                    for (Map.Entry<Item, BitSet> en : closure1(seed).entrySet()) {
                        Item it = en.getKey();
                        Production p = prods.get(it.prod());
                        if (it.dot() >= p.body().size()) {
                            continue;
                        }
                        int target = st.transitions.get(p.body().get(it.dot()));
                        int idx = states.get(target).kernelIndex.get(new Item(it.prod(), it.dot() + 1));
                        BitSet bs = en.getValue();
                        for (int b = bs.nextSetBit(0); b >= 0; b = bs.nextSetBit(b + 1)) {
                            if (b == hash) {
                                targets.add(new int[] {target, idx});
                            } else {
                                states.get(target).lookaheads[idx].set(b);
                            }
                        }
                    }
                    perKernel.add(targets);
                }
                propagation.add(perKernel);
            }
            boolean changed = true;
            while (changed) {
                changed = false;
                for (int s = 0; s < states.size(); s++) {
                    State st = states.get(s);
                    for (int k = 0; k < st.kernel.size(); k++) {
                        BitSet src = st.lookaheads[k];
                        for (int[] t : propagation.get(s).get(k)) {
                            BitSet dst = states.get(t[0]).lookaheads[t[1]];
                            BitSet before = (BitSet) dst.clone();
                            dst.or(src);
                            if (!dst.equals(before)) {
                                changed = true;
                            }
                        }
                    }
                }
            }
        }

        LalrTables execute() {
            listener.stageStarted("LALR(1) tables");
            buildLr0();
            computeLookaheads();
            List<LalrState> out = new ArrayList<>();
            List<GrammarCompilationException.Problem> unresolved = new ArrayList<>();
            for (int s = 0; s < states.size(); s++) {
                out.add(buildState(s, unresolved));
            }
            if (!unresolved.isEmpty()) {
                throw GrammarCompilationException.ofProblems(unresolved);
            }
            listener.stageCompleted("LALR(1) tables", out.size() + " states");
            return new LalrTables(out, 0);
        }

        LalrState buildState(int s, List<GrammarCompilationException.Problem> unresolved) {
            State st = states.get(s);
            Map<Integer, List<LalrAction>> candidates = new TreeMap<>();
            List<LalrAction> gotos = new ArrayList<>();
            for (Map.Entry<Integer, Integer> t : st.transitions.entrySet()) {
                if (isNonTerminal[t.getKey()]) {
                    gotos.add(new LalrAction.Goto(t.getKey(), t.getValue()));
                } else {
                    candidates.computeIfAbsent(t.getKey(), k -> new ArrayList<>())
                            .add(new LalrAction.Shift(t.getKey(), t.getValue()));
                }
            }
            Map<Item, BitSet> seed = new LinkedHashMap<>();
            for (int k = 0; k < st.kernel.size(); k++) {
                seed.put(st.kernel.get(k), st.lookaheads[k]);
            }
            for (Map.Entry<Item, BitSet> en : closure1(seed).entrySet()) {
                Item it = en.getKey();
                Production p = prods.get(it.prod());
                if (it.dot() < p.body().size()) {
                    continue;
                }
                BitSet bs = en.getValue();
                for (int b = bs.nextSetBit(0); b >= 0; b = bs.nextSetBit(b + 1)) {
                    if (b == hash) {
                        continue;
                    }
                    LalrAction action = it.prod() == augProd
                            ? new LalrAction.Accept(b) : new LalrAction.Reduce(b, it.prod());
                    candidates.computeIfAbsent(b, k -> new ArrayList<>()).add(action);
                }
            }
            List<LalrAction> actions = new ArrayList<>();
            for (Map.Entry<Integer, List<LalrAction>> en : candidates.entrySet()) {
                List<LalrAction> list = en.getValue();
                if (list.size() == 1) {
                    actions.add(list.get(0));
                    continue;
                }
                list.sort(Comparator.comparingInt((LalrAction a) -> a instanceof LalrAction.Shift ? 0 : 1)
                        .thenComparingInt(LalrAction::target));
                boolean hasShift = list.get(0) instanceof LalrAction.Shift;
                Conflict conflict = new Conflict(s, in.symbols().get(en.getKey()),
                        hasShift ? ConflictKind.SHIFT_REDUCE : ConflictKind.REDUCE_REDUCE,
                        list, in.productions(), in.symbols());
                listener.conflictDetected(conflict);
                Resolution r = strategy.resolve(conflict);
                if (r instanceof Resolution.Choose c) {
                    if (!list.contains(c.action())) {
                        throw new IllegalStateException("Strategy chose an action that is not a candidate");
                    }
                    listener.conflictResolved(conflict, c);
                    actions.add(c.action());
                } else {
                    unresolved.add(new GrammarCompilationException.Problem(
                            conflict.describe() + "\n    (" + ((Resolution.Unresolved) r).reason() + ")",
                            null, null, List.of(), conflict));
                }
            }
            actions.addAll(gotos);
            if (goldOrder) {
                // GOLD lists accept, then shifts, then gotos, then reduces, each by symbol index
                actions.sort(Comparator.comparingInt(LalrOneTableBuilder::goldRank)
                        .thenComparingInt(LalrAction::symbolId));
            } else {
                actions.sort(Comparator.comparingInt(LalrAction::symbolId));
            }
            return new LalrState(actions);
        }
    }
}
