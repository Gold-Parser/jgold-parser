package com.goldparser.lsp.analysis;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Nullability, FIRST and FOLLOW sets of the nonterminals of a grammar, computed from its rules as written (so they
 * are available while the grammar is being edited). Terminals are shown by their display name; the end of the input
 * is {@code EOF}.
 */
public final class FirstFollow {
    /** The name shown for the end of the input. */
    public static final String EOF = "EOF";

    private final Map<String, Set<String>> first = new HashMap<>();
    private final Map<String, Set<String>> follow = new HashMap<>();
    private final Set<String> nullable = new HashSet<>();
    private final List<Rule> rules;

    /**
     * @param rules       the rules of the grammar
     * @param startSymbol the name of the start symbol, whose FOLLOW holds {@code EOF}; may be {@code null}
     */
    public FirstFollow(List<Rule> rules, String startSymbol) {
        this.rules = rules;
        for (Rule r : rules) {
            first.computeIfAbsent(NameKey.of(r.head()), k -> new TreeSet<>(order()));
            follow.computeIfAbsent(NameKey.of(r.head()), k -> new TreeSet<>(order()));
        }
        if (startSymbol != null && follow.containsKey(NameKey.of(startSymbol))) {
            follow.get(NameKey.of(startSymbol)).add(EOF);
        }
        computeNullable();
        computeFirst();
        computeFollow();
    }

    private static Comparator<String> order() {
        return Comparator.comparing((String s) -> s.toLowerCase(java.util.Locale.ROOT)).thenComparing(s -> s);
    }

    /** @return whether the nonterminal can derive the empty string */
    public boolean nullable(String name) {
        return nullable.contains(NameKey.of(name));
    }

    /** @return the terminals a sentence of the nonterminal can start with, sorted; empty if it is unknown */
    public Set<String> first(String name) {
        return first.getOrDefault(NameKey.of(name), Set.of());
    }

    /** @return the terminals that can follow the nonterminal, sorted; empty if it is unknown */
    public Set<String> follow(String name) {
        return follow.getOrDefault(NameKey.of(name), Set.of());
    }

    private void computeNullable() {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Rule r : rules) {
                for (List<RuleSymbol> body : r.alternatives()) {
                    if (!nullable.contains(NameKey.of(r.head())) && allNullable(body, 0)) {
                        nullable.add(NameKey.of(r.head()));
                        changed = true;
                    }
                }
            }
        }
    }

    private boolean allNullable(List<RuleSymbol> body, int from) {
        for (int i = from; i < body.size(); i++) {
            RuleSymbol s = body.get(i);
            if (!s.nonTerminal() || !nullable.contains(NameKey.of(s.name()))) {
                return false;
            }
        }
        return true;
    }

    private void computeFirst() {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Rule r : rules) {
                Set<String> target = first.get(NameKey.of(r.head()));
                for (List<RuleSymbol> body : r.alternatives()) {
                    for (RuleSymbol s : body) {
                        if (!s.nonTerminal()) {
                            changed |= target.add(s.display());
                            break;
                        }
                        changed |= target.addAll(first.getOrDefault(NameKey.of(s.name()), Set.of()));
                        if (!nullable.contains(NameKey.of(s.name()))) {
                            break;
                        }
                    }
                }
            }
        }
    }

    private void computeFollow() {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Rule r : rules) {
                for (List<RuleSymbol> body : r.alternatives()) {
                    for (int i = 0; i < body.size(); i++) {
                        RuleSymbol s = body.get(i);
                        Set<String> target = s.nonTerminal() ? follow.get(NameKey.of(s.name())) : null;
                        if (target != null) {
                            changed |= addFollowOfTail(target, body, i + 1, r.head());
                        }
                    }
                }
            }
        }
    }

    /** Adds what can start the symbols after position {@code from}, and the head's FOLLOW if they can all vanish. */
    private boolean addFollowOfTail(Set<String> target, List<RuleSymbol> body, int from, String head) {
        boolean changed = false;
        for (int j = from; j < body.size(); j++) {
            RuleSymbol next = body.get(j);
            if (!next.nonTerminal()) {
                return target.add(next.display()) | changed;
            }
            changed |= target.addAll(first.getOrDefault(NameKey.of(next.name()), Set.of()));
            if (!nullable.contains(NameKey.of(next.name()))) {
                return changed;
            }
        }
        return target.addAll(follow.get(NameKey.of(head))) | changed;
    }
}
