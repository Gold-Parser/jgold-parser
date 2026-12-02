package com.goldparser.generator;

import com.goldparser.model.CharSet;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Merges DFA states that cannot be told apart, by partition refinement (Moore's algorithm).
 *
 * <p>Two states are merged only if they accept the same symbol (or none) and, for every character, either both have
 * no transition or both move to states that are themselves merged. So the lexer built from the result accepts exactly
 * the same text with the same symbols, and also <em>fails</em> at exactly the same character: a state with no way out
 * is never merged with a missing transition. Nothing is removed except duplicates, and unreachable states.
 *
 * <p>The state reached from the initial state keeps the index 0 in the result; other states are numbered in the order
 * a breadth-first walk meets them, and the character set table keeps only the sets that are still used.
 */
public final class DfaMinimizer {

    /** What a state does, seen through the current partition: its block, and where each set of characters leads. */
    private record Signature(int block, List<Move> moves) { }

    /** All characters that lead from a state into one block. */
    private record Move(int targetBlock, CharSet chars) { }

    /**
     * @param tables the DFA to minimize
     * @return an equivalent DFA with as few states as possible
     */
    public DfaTables minimize(DfaTables tables) {
        int[] block = refine(tables);
        return rebuild(tables, block);
    }

    // ----- refinement ---------------------------------------------------------------------------------

    /**
     * @param tables a DFA
     * @return for each state, the number of its block once no block can be split any further: states with the same
     *         number cannot be told apart
     */
    public int[] partition(DfaTables tables) {
        return refine(tables);
    }

    /** @return for each state, the number of its block once no block can be split any further */
    private int[] refine(DfaTables tables) {
        List<DfaState> states = tables.states();
        int n = states.size();
        int[] block = new int[n];
        Map<Integer, Integer> byAccept = new HashMap<>();
        for (int s = 0; s < n; s++) {
            block[s] = byAccept.computeIfAbsent(states.get(s).acceptSymbol(), k -> byAccept.size());
        }
        int blocks = byAccept.size();
        while (true) {
            Map<Signature, Integer> ids = new LinkedHashMap<>();
            int[] next = new int[n];
            for (int s = 0; s < n; s++) {
                Signature signature = new Signature(block[s], moves(tables, s, block));
                next[s] = ids.computeIfAbsent(signature, k -> ids.size());
            }
            block = next;
            if (ids.size() == blocks) {
                return block;
            }
            blocks = ids.size();
        }
    }

    /** The transitions of state {@code s} grouped by target block, characters merged, ordered by block. */
    private static List<Move> moves(DfaTables tables, int s, int[] block) {
        Map<Integer, CharSet> byBlock = new TreeMap<>();
        for (DfaEdge e : tables.states().get(s).edges()) {
            byBlock.merge(block[e.target()], tables.charSets().get(e.charSetIndex()), CharSet::union);
        }
        List<Move> moves = new ArrayList<>(byBlock.size());
        byBlock.forEach((target, chars) -> moves.add(new Move(target, chars)));
        return moves;
    }

    // ----- result -------------------------------------------------------------------------------------

    private DfaTables rebuild(DfaTables tables, int[] block) {
        List<DfaState> states = tables.states();
        int blocks = 0;
        for (int b : block) {
            blocks = Math.max(blocks, b + 1);
        }
        int[] representative = new int[blocks];
        java.util.Arrays.fill(representative, -1);
        for (int s = 0; s < block.length; s++) {
            if (representative[block[s]] < 0) {
                representative[block[s]] = s;
            }
        }

        // number the blocks reachable from the initial state in breadth-first order
        int[] newIndex = new int[blocks];
        java.util.Arrays.fill(newIndex, -1);
        List<Integer> order = new ArrayList<>();
        Deque<Integer> queue = new ArrayDeque<>();
        int start = block[tables.initialState()];
        newIndex[start] = 0;
        order.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            int b = queue.poll();
            for (Move m : moves(tables, representative[b], block)) {
                if (newIndex[m.targetBlock()] < 0) {
                    newIndex[m.targetBlock()] = order.size();
                    order.add(m.targetBlock());
                    queue.add(m.targetBlock());
                }
            }
        }
        List<CharSet> charSets = new ArrayList<>();
        Map<CharSet, Integer> charSetIds = new HashMap<>();
        List<DfaState> result = new ArrayList<>();
        for (int b : order) {
            DfaState representativeState = states.get(representative[b]);
            DfaState.Builder builder = DfaState.builder();
            if (representativeState.accepting()) {
                builder.accept(representativeState.acceptSymbol());
            }
            List<Move> moves = new ArrayList<>(moves(tables, representative[b], block));
            moves.sort(Comparator.comparingInt(m -> newIndex[m.targetBlock()]));
            for (Move m : moves) {
                Integer id = charSetIds.get(m.chars());
                if (id == null) {
                    id = charSets.size();
                    charSets.add(m.chars());
                    charSetIds.put(m.chars(), id);
                }
                builder.edge(id, newIndex[m.targetBlock()]);
            }
            result.add(builder.build());
        }
        return new DfaTables(charSets, result, 0);
    }
}
