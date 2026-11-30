package com.goldparser.inspect.flags;

import com.goldparser.inspect.table.Tables;
import com.goldparser.model.CharSet;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import com.goldparser.model.Symbol;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the terminals whose DFA is a single path of one-character (or one-letter, either case) steps to a state
 * that accepts and goes nowhere: literals such as {@code '+'} or {@code else}.
 */
public final class SingleLexemeFinder {
    /**
     * @param tables the file's tables
     * @return the terminals that match one fixed text, in symbol order
     */
    public List<LexemeMatch> find(Tables tables) {
        int start = tables.initialDfa().orElse(0);
        Map<Integer, Integer> inDegree = inDegrees(tables);
        Map<Integer, DfaEdge> via = new HashMap<>();
        Map<Integer, Integer> parent = shortestPaths(tables, start, via);
        List<LexemeMatch> found = new ArrayList<>();
        for (Symbol symbol : tables.symbols().values()) {
            Optional<Integer> accepting = soleLeafAccepting(tables, symbol.index());
            if (accepting.isPresent() && parent.containsKey(accepting.get())) {
                spell(tables, start, accepting.get(), parent, via, inDegree)
                        .ifPresent(text -> found.add(new LexemeMatch(symbol.index(), text)));
            }
        }
        return found;
    }

    private Map<Integer, Integer> inDegrees(Tables tables) {
        Map<Integer, Integer> inDegree = new HashMap<>();
        tables.dfaStates().values().forEach(d -> d.edges().forEach(e -> inDegree.merge(e.target(), 1, Integer::sum)));
        return inDegree;
    }

    private Map<Integer, Integer> shortestPaths(Tables tables, int start, Map<Integer, DfaEdge> via) {
        Map<Integer, Integer> parent = new HashMap<>();
        parent.put(start, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            int current = queue.poll();
            DfaState state = tables.dfaStates().get(current);
            for (DfaEdge e : state == null ? List.<DfaEdge>of() : state.edges()) {
                if (parent.putIfAbsent(e.target(), current) == null) {
                    via.put(e.target(), e);
                    queue.add(e.target());
                }
            }
        }
        return parent;
    }

    private Optional<Integer> soleLeafAccepting(Tables tables, int symbol) {
        List<Integer> states = tables.dfaStates().entrySet().stream()
                .filter(e -> e.getValue().accepting() && e.getValue().acceptSymbol() == symbol)
                .map(Map.Entry::getKey).toList();
        boolean sole = states.size() == 1 && tables.dfaStates().get(states.get(0)).edges().isEmpty();
        return sole ? Optional.of(states.get(0)) : Optional.empty();
    }

    private Optional<String> spell(Tables tables, int start, int end, Map<Integer, Integer> parent,
                                   Map<Integer, DfaEdge> via, Map<Integer, Integer> inDegree) {
        StringBuilder text = new StringBuilder();
        for (int state = end; state != start; state = parent.get(state)) {
            CharSet set = tables.charSets().get(via.get(state).charSetIndex());
            if (inDegree.getOrDefault(state, 0) != 1 || set == null || !isOneCharacter(set)) {
                return Optional.empty();
            }
            text.insert(0, Character.toChars(set.ranges().get(set.ranges().size() - 1).lo()));
        }
        return text.length() == 0 ? Optional.empty() : Optional.of(text.toString());
    }

    private boolean isOneCharacter(CharSet set) {
        List<CharSet.Range> r = set.ranges();
        long size = r.stream().mapToLong(x -> x.hi() - x.lo() + 1L).sum();
        return size == 1 || size == 2 && r.size() == 2
                && Character.toLowerCase(r.get(0).lo()) == Character.toLowerCase(r.get(1).lo());
    }
}
