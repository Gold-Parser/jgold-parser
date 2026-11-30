package com.goldparser.inspect.diff;

import java.util.ArrayList;
import java.util.List;

/**
 * The lines that two versions of a record do not share.
 *
 * @param onlyInA lines of A that B lacks
 * @param onlyInB lines of B that A lacks
 */
public record LineDelta(List<String> onlyInA, List<String> onlyInB) {
    /**
     * @param a the lines of A
     * @param b the lines of B
     * @return what remains of each after the lines they share are removed; a line that occurs twice is shared
     *         only as often as it occurs in both
     */
    public static LineDelta between(List<String> a, List<String> b) {
        List<String> onlyA = new ArrayList<>(a);
        List<String> onlyB = new ArrayList<>(b);
        a.forEach(onlyB::remove);
        b.forEach(onlyA::remove);
        return new LineDelta(onlyA, onlyB);
    }

    /** @return whether the two versions are the same */
    public boolean isEmpty() {
        return onlyInA.isEmpty() && onlyInB.isEmpty();
    }
}
