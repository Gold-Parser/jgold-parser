package com.goldparser.decompile;

import com.goldparser.grammar.RegexNode;
import com.goldparser.model.CharSet;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds {@link RegexNode} trees that are already in a short, readable form: sequences and alternations are
 * flattened, runs of literals and sets of single characters are merged, and {@code x x*} becomes {@code x+}.
 * The empty sequence {@link #EPSILON} stands for "nothing", so that automata can be turned into expressions.
 */
public final class RegexAlgebra {
    /** The expression that matches the empty text. */
    public static final RegexNode EPSILON = new RegexNode.Sequence(List.of());

    private final boolean caseSensitive;

    /** @param caseSensitive whether the lexer tells upper and lower case apart (if not, {@code [Ii]} is {@code 'i'}) */
    public RegexAlgebra(boolean caseSensitive) {
        this.caseSensitive = caseSensitive;
    }

    /** @return whether {@code n} matches only the empty text */
    public static boolean isEpsilon(RegexNode n) {
        return n instanceof RegexNode.Sequence s && s.parts().isEmpty();
    }

    /** @return whether {@code n} can match the empty text */
    public static boolean isNullable(RegexNode n) {
        if (n instanceof RegexNode.ZeroOrMore || n instanceof RegexNode.ZeroOrOne) {
            return true;
        }
        if (n instanceof RegexNode.OneOrMore p) {
            return isNullable(p.inner());
        }
        if (n instanceof RegexNode.Sequence s) {
            return s.parts().stream().allMatch(RegexAlgebra::isNullable);
        }
        return n instanceof RegexNode.Alternation a && a.options().stream().anyMatch(RegexAlgebra::isNullable);
    }

    /** @return the number of nodes in {@code n} */
    public static int size(RegexNode n) {
        if (n instanceof RegexNode.Sequence s) {
            return 1 + s.parts().stream().mapToInt(RegexAlgebra::size).sum();
        }
        if (n instanceof RegexNode.Alternation a) {
            return 1 + a.options().stream().mapToInt(RegexAlgebra::size).sum();
        }
        if (n instanceof RegexNode.ZeroOrMore z) {
            return 1 + size(z.inner());
        }
        if (n instanceof RegexNode.OneOrMore o) {
            return 1 + size(o.inner());
        }
        if (n instanceof RegexNode.ZeroOrOne o) {
            return 1 + size(o.inner());
        }
        return 1;
    }

    /**
     * @param set the characters one position can hold
     * @return a literal for a single character (or, in a case-insensitive lexer, one letter in both cases),
     *         otherwise a set; in a case-insensitive lexer a lone letter stays a set, for a literal would match both cases
     */
    public RegexNode chars(CharSet set) {
        if (set.size() == 1) {
            char c = (char) set.ranges().get(0).lo();
            return caseSensitive || !isCased(c) ? new RegexNode.Literal(String.valueOf(c)) : new RegexNode.Chars(set);
        }
        if (!caseSensitive && set.size() == 2) {
            String two = set.toRawChars();
            char lower = Character.toLowerCase(two.charAt(0));
            if (Character.isLetter(lower) && lower == Character.toLowerCase(two.charAt(1))) {
                return new RegexNode.Literal(String.valueOf(lower));
            }
        }
        return new RegexNode.Chars(set);
    }

    /**
     * @param c a character
     * @return whether it has another-case form: in a case-insensitive lexer a literal stands for both, so a set of
     *         this one character alone cannot be written as a literal
     */
    public static boolean isCased(int c) {
        return Character.toLowerCase(c) != c || Character.toUpperCase(c) != c;
    }

    /** @return {@code a b} */
    public RegexNode concat(RegexNode a, RegexNode b) {
        List<RegexNode> parts = new ArrayList<>();
        for (RegexNode n : List.of(a, b)) {
            for (RegexNode p : n instanceof RegexNode.Sequence s ? s.parts() : List.of(n)) {
                append(parts, p);
            }
        }
        return parts.isEmpty() ? EPSILON : parts.size() == 1 ? parts.get(0) : new RegexNode.Sequence(parts);
    }

    private static void append(List<RegexNode> parts, RegexNode p) {
        if (parts.isEmpty()) {
            parts.add(p);
            return;
        }
        int last = parts.size() - 1;
        RegexNode before = parts.get(last);
        if (before instanceof RegexNode.Literal x && p instanceof RegexNode.Literal y) {
            parts.set(last, new RegexNode.Literal(x.text() + y.text()));
        } else if (p instanceof RegexNode.ZeroOrMore z && z.inner().equals(before)) {
            parts.set(last, new RegexNode.OneOrMore(before));
        } else if (before instanceof RegexNode.ZeroOrMore z && z.inner().equals(p)) {
            parts.set(last, new RegexNode.OneOrMore(p));
        } else {
            parts.add(p);
        }
    }

    /** @return {@code a | b} */
    public RegexNode union(RegexNode a, RegexNode b) {
        if (a.equals(b)) {
            return a;
        }
        if (isEpsilon(a)) {
            return optional(b);
        }
        if (isEpsilon(b)) {
            return optional(a);
        }
        List<RegexNode> options = new ArrayList<>();
        for (RegexNode n : List.of(a, b)) {
            for (RegexNode o : n instanceof RegexNode.Alternation alt ? alt.options() : List.of(n)) {
                addOption(options, o);
            }
        }
        return options.size() == 1 ? options.get(0) : new RegexNode.Alternation(options);
    }

    private void addOption(List<RegexNode> options, RegexNode o) {
        for (int i = 0; i < options.size(); i++) {
            RegexNode merged = merge(options.get(i), o);
            if (merged != null) {
                options.set(i, merged);
                return;
            }
        }
        options.add(o);
    }

    /** @return one expression for both, if they are single characters or share their first part; else {@code null} */
    private RegexNode merge(RegexNode x, RegexNode y) {
        if (x.equals(y)) {
            return x;
        }
        CharSet cx = singleChars(x);
        CharSet cy = singleChars(y);
        if (cx != null && cy != null) {
            return chars(cx.union(cy));
        }
        List<RegexNode> px = x instanceof RegexNode.Sequence s ? s.parts() : List.of(x);
        List<RegexNode> py = y instanceof RegexNode.Sequence s ? s.parts() : List.of(y);
        if (px.isEmpty() || py.isEmpty() || !px.get(0).equals(py.get(0)) || px.size() + py.size() <= 2) {
            return null;
        }
        RegexNode head = px.get(0);
        RegexNode restX = rest(px);
        RegexNode restY = rest(py);
        return concat(head, union(restX, restY));
    }

    private RegexNode rest(List<RegexNode> parts) {
        RegexNode r = EPSILON;
        for (RegexNode p : parts.subList(1, parts.size())) {
            r = concat(r, p);
        }
        return r;
    }

    /** @return the characters if {@code n} matches exactly one character, else {@code null} */
    private CharSet singleChars(RegexNode n) {
        if (n instanceof RegexNode.Chars c) {
            return c.set();
        }
        if (n instanceof RegexNode.Literal l && l.text().length() == 1) {
            CharSet one = CharSet.ofChar(l.text().charAt(0));
            return caseSensitive ? one : one.withCaseVariants();
        }
        return null;
    }

    /** @return {@code a*} */
    public RegexNode star(RegexNode a) {
        if (isEpsilon(a) || a instanceof RegexNode.ZeroOrMore) {
            return a;
        }
        if (a instanceof RegexNode.OneOrMore o) {
            return new RegexNode.ZeroOrMore(o.inner());
        }
        if (a instanceof RegexNode.ZeroOrOne o) {
            return new RegexNode.ZeroOrMore(o.inner());
        }
        return new RegexNode.ZeroOrMore(a);
    }

    /** @return {@code a?} */
    public RegexNode optional(RegexNode a) {
        if (isNullable(a)) {
            return a;
        }
        return new RegexNode.ZeroOrOne(a);
    }
}
