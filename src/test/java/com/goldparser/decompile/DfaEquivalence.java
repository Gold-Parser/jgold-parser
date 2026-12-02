package com.goldparser.decompile;

import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Test helper: finds a text that two compiled grammars' lexers scan differently. */
final class DfaEquivalence {
    private DfaEquivalence() { }

    /** @return a description of the first difference, or empty if both lexers accept the same symbols for the same texts */
    static Optional<String> firstDifference(CompiledGrammar a, CompiledGrammar b) {
        boolean[] liveA = live(a);
        boolean[] liveB = live(b);
        Set<List<Integer>> seen = new HashSet<>();
        Deque<int[]> queue = new ArrayDeque<>();
        Deque<String> paths = new ArrayDeque<>();
        queue.add(new int[] {a.initialDfaState(), b.initialDfaState()});
        paths.add("");
        seen.add(List.of(a.initialDfaState(), b.initialDfaState()));
        while (!queue.isEmpty()) {
            int[] pair = queue.poll();
            String path = paths.poll();
            DfaState sa = a.dfaStates().get(pair[0]);
            DfaState sb = b.dfaStates().get(pair[1]);
            String la = label(a, sa);
            String lb = label(b, sb);
            if (!la.equalsIgnoreCase(lb)) {
                return Optional.of("after \"" + path + "\": " + la + " vs " + lb);
            }
            List<Integer> bounds = new ArrayList<>();
            for (DfaState s : List.of(sa)) {
                s.edges().forEach(e -> a.charSets().get(e.charSetIndex()).ranges().forEach(r -> {
                    bounds.add(r.lo());
                }));
            }
            sb.edges().forEach(e -> b.charSets().get(e.charSetIndex()).ranges().forEach(r -> bounds.add(r.lo())));
            Set<Integer> probes = new HashSet<>(bounds);
            for (int c : probes) {
                int ta = target(a, sa, c, liveA);
                int tb = target(b, sb, c, liveB);
                if ((ta < 0) != (tb < 0)) {
                    return Optional.of("after \"" + path + "\": character " + c + " is " + (ta < 0 ? "rejected" : "accepted")
                            + " by the first only");
                }
                if (ta >= 0 && seen.add(List.of(ta, tb))) {
                    queue.add(new int[] {ta, tb});
                    paths.add(path + (char) c);
                }
            }
            for (CharSet.Range r : allRanges(a, sa, b, sb)) {
                int mid = r.lo();
                int ta = target(a, sa, mid, liveA);
                int tb = target(b, sb, mid, liveB);
                if ((ta < 0) != (tb < 0)) {
                    return Optional.of("after \"" + path + "\": character " + mid + " differs");
                }
            }
        }
        return Optional.empty();
    }

    private static List<CharSet.Range> allRanges(CompiledGrammar a, DfaState sa, CompiledGrammar b, DfaState sb) {
        List<CharSet.Range> out = new ArrayList<>();
        sa.edges().forEach(e -> out.addAll(a.charSets().get(e.charSetIndex()).ranges()));
        sb.edges().forEach(e -> out.addAll(b.charSets().get(e.charSetIndex()).ranges()));
        return out;
    }

    /** @return per state, whether an accepting state can still be reached: a dead end is the same as no transition */
    private static boolean[] live(CompiledGrammar g) {
        int n = g.dfaStates().size();
        boolean[] live = new boolean[n];
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int s = 0; s < n; s++) {
                DfaState state = g.dfaStates().get(s);
                boolean now = live[s] || state.accepting() || state.edges().stream().anyMatch(e -> live[e.target()]);
                if (now != live[s]) {
                    live[s] = now;
                    changed = true;
                }
            }
        }
        return live;
    }

    private static int target(CompiledGrammar g, DfaState s, int c, boolean[] live) {
        for (DfaEdge e : s.edges()) {
            if (g.charSets().get(e.charSetIndex()).contains(c)) {
                return live[e.target()] ? e.target() : -1;
            }
        }
        return -1;
    }

    private static String label(CompiledGrammar g, DfaState s) {
        if (!s.accepting()) {
            return "-";
        }
        Symbol sym = g.symbol(s.acceptSymbol());
        return sym.kind() == SymbolKind.GROUP_START || sym.kind() == SymbolKind.GROUP_END
                ? sym.kind().name() : sym.name();
    }
}
