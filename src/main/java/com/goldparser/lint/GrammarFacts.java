package com.goldparser.lint;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.Production;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Nullability, productivity, reachability and shortest sentences of a compiled grammar's symbols. */
final class GrammarFacts {
    final CompiledGrammar g;
    /** Shortest terminal string each symbol derives (a terminal derives itself); {@code null} if none. */
    final List<List<Integer>> yield;
    final boolean[] reachable;

    GrammarFacts(CompiledGrammar g) {
        this.g = g;
        int n = g.symbols().size();
        yield = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            yield.add(g.symbol(i).isNonTerminal() ? null : List.of(i));
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Production p : g.productions()) {
                List<Integer> s = sentence(p.body());
                List<Integer> old = yield.get(p.head());
                if (s != null && (old == null || s.size() < old.size())) {
                    yield.set(p.head(), s);
                    changed = true;
                }
            }
        }
        reachable = new boolean[n];
        ArrayDeque<Integer> work = new ArrayDeque<>();
        reachable[g.startSymbolIndex()] = true;
        work.add(g.startSymbolIndex());
        while (!work.isEmpty()) {
            int h = work.poll();
            for (Production p : g.productions()) {
                if (p.head() == h) {
                    for (int s : p.body()) {
                        if (g.symbol(s).isNonTerminal() && !reachable[s]) {
                            reachable[s] = true;
                            work.add(s);
                        }
                    }
                }
            }
        }
    }

    /** The concatenated shortest sentences of {@code symbols}, or {@code null} if one of them derives none. */
    List<Integer> sentence(List<Integer> symbols) {
        List<Integer> out = new ArrayList<>();
        for (int s : symbols) {
            List<Integer> y = yield.get(s);
            if (y == null) {
                return null;
            }
            out.addAll(y);
        }
        return out;
    }

    boolean productive(int symbol) {
        return yield.get(symbol) != null;
    }

    boolean nullable(int symbol) {
        return g.symbol(symbol).isNonTerminal() && yield.get(symbol) != null && yield.get(symbol).isEmpty();
    }

    /** Terminals of a sentence, shown space-separated. */
    String show(List<Integer> terminals) {
        StringBuilder sb = new StringBuilder();
        for (int t : terminals) {
            sb.append(sb.length() > 0 ? " " : "").append(g.symbol(t).displayName());
        }
        return sb.toString();
    }

    /** {@code <A> ::= x <B>}, with the dot before body symbol {@code dot} when {@code dot >= 0}. */
    String show(Production p, int dot) {
        StringBuilder sb = new StringBuilder(g.symbol(p.head()).displayName()).append(" ::=");
        if (p.isEmpty() && dot < 0) {
            return sb.append(" <>").toString();
        }
        for (int i = 0; i <= p.body().size(); i++) {
            if (i == dot) {
                sb.append(" .");
            }
            if (i < p.body().size()) {
                sb.append(' ').append(g.symbol(p.body().get(i)).displayName());
            }
        }
        return sb.toString();
    }
}
