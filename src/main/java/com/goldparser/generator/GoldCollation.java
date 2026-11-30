package com.goldparser.generator;

import java.util.Comparator;

/**
 * Orders names the way GOLD Parser Builder (a .NET program using culture-aware string comparison) orders its
 * symbol table: case-insensitively, punctuation before digits before letters, and with hyphens and apostrophes
 * carrying no weight of their own, so {@code -} sorts before {@code (}. Ties are broken lower case first, then by
 * code point.
 *
 * <p>The punctuation sequence is the one observed in tables written by GOLD, not the full Windows weight table;
 * characters outside ASCII sort after the ASCII letters by code point.
 */
public final class GoldCollation implements Comparator<String> {
    /** The shared instance. */
    public static final GoldCollation INSTANCE = new GoldCollation();

    private static final String PUNCTUATION = "_,;!?.\"()*/:[\\]{}@&#%`^+<=>|~$";

    private GoldCollation() {
    }

    @Override
    public int compare(String a, String b) {
        int primary = comparePrimary(a, b);
        if (primary != 0) {
            return primary;
        }
        // Equal ignoring case and ignorable characters: weightless characters, then case, then code points.
        int ignorable = Integer.compare(countIgnorable(a), countIgnorable(b));
        if (ignorable != 0) {
            return -ignorable;   // the string with more ignorable characters sorts first ("-" before "")
        }
        for (int i = 0, n = Math.min(a.length(), b.length()); i < n; i++) {
            char x = a.charAt(i);
            char y = b.charAt(i);
            if (x != y) {
                boolean xl = Character.isLowerCase(x);
                boolean yl = Character.isLowerCase(y);
                if (xl != yl) {
                    return xl ? -1 : 1;
                }
                return Character.compare(x, y);
            }
        }
        return Integer.compare(a.length(), b.length());
    }

    private static boolean ignorable(char c) {
        return c == '-' || c == '\'';
    }

    private static int countIgnorable(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (ignorable(s.charAt(i))) {
                n++;
            }
        }
        return n;
    }

    private static int comparePrimary(String a, String b) {
        int i = 0;
        int j = 0;
        while (true) {
            while (i < a.length() && ignorable(a.charAt(i))) {
                i++;
            }
            while (j < b.length() && ignorable(b.charAt(j))) {
                j++;
            }
            if (i == a.length() || j == b.length()) {
                return Boolean.compare(i < a.length(), j < b.length());
            }
            int w = Integer.compare(weight(a.charAt(i++)), weight(b.charAt(j++)));
            if (w != 0) {
                return w;
            }
        }
    }

    private static int weight(char c) {
        if (c <= ' ') {
            return c;
        }
        int p = PUNCTUATION.indexOf(c);
        if (p >= 0) {
            return 0x100 + p;
        }
        if (c >= '0' && c <= '9') {
            return 0x200 + c;
        }
        if (Character.isLetter(c)) {
            return 0x300 + Character.toLowerCase(c);
        }
        return 0x10000 + c;
    }
}
