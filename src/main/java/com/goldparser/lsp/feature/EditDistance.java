package com.goldparser.lsp.feature;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Finds the names closest to a misspelt one. */
final class EditDistance {
    private static final int MAX_SUGGESTIONS = 3;

    private EditDistance() { }

    /** @return the Levenshtein distance between two names, ignoring case */
    static int between(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT);
        String y = b.toLowerCase(Locale.ROOT);
        int[] previous = new int[y.length() + 1];
        int[] current = new int[y.length() + 1];
        for (int j = 0; j <= y.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= x.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= y.length(); j++) {
                int cost = x.charAt(i - 1) == y.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[y.length()];
    }

    /**
     * @return up to three candidates that differ from {@code name} by at most a third of its length (one character for
     *         short names, else at least two), the closest first
     */
    static List<String> closest(String name, List<String> candidates) {
        int limit = name.length() <= 3 ? 1 : Math.max(2, name.length() / 3);
        return candidates.stream().filter(c -> !c.equalsIgnoreCase(name) && between(name, c) <= limit)
                .sorted(Comparator.comparingInt(c -> between(name, c))).limit(MAX_SUGGESTIONS).toList();
    }
}
