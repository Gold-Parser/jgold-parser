package com.goldparser.grammar;

import com.goldparser.model.CharSet;
import java.util.List;

/**
 * Abstract syntax of a terminal definition (GOLD regular expression). Sealed so that the DFA builder's
 * {@code switch} is exhaustive.
 */
public sealed interface RegexNode {

    /** A literal string; folded to both cases when the grammar is case-insensitive. */
    record Literal(String text) implements RegexNode { }

    /** Any single character of a set. */
    record Chars(CharSet set) implements RegexNode { }

    /** Concatenation. */
    record Sequence(List<RegexNode> parts) implements RegexNode {
        public Sequence { parts = List.copyOf(parts); }
    }

    /** Alternation ({@code a | b}). */
    record Alternation(List<RegexNode> options) implements RegexNode {
        public Alternation { options = List.copyOf(options); }
    }

    /** Kleene closure ({@code x*}). */
    record ZeroOrMore(RegexNode inner) implements RegexNode { }

    /** One or more ({@code x+}). */
    record OneOrMore(RegexNode inner) implements RegexNode { }

    /** Optional ({@code x?}). */
    record ZeroOrOne(RegexNode inner) implements RegexNode { }

    /**
     * Whether this expression matches exactly one fixed string. The lexer generator gives such "keyword"
     * terminals priority over pattern terminals that match the same text.
     *
     * @return {@code true} for literals and sequences of literals
     */
    default boolean isLiteral() {
        if (this instanceof Literal) {
            return true;
        }
        return this instanceof Sequence s && s.parts().stream().allMatch(RegexNode::isLiteral);
    }

    /**
     * @return every character this expression can match, as one set (the union of its literals and character sets)
     */
    default CharSet alphabet() {
        if (this instanceof Literal) {
            return CharSet.of(((Literal) this).text());
        }
        if (this instanceof Chars) {
            return ((Chars) this).set();
        }
        CharSet all = CharSet.empty();
        if (this instanceof Sequence) {
            for (RegexNode part : ((Sequence) this).parts()) {
                all = all.union(part.alphabet());
            }
        } else if (this instanceof Alternation) {
            for (RegexNode option : ((Alternation) this).options()) {
                all = all.union(option.alphabet());
            }
        } else if (this instanceof ZeroOrMore) {
            all = ((ZeroOrMore) this).inner().alphabet();
        } else if (this instanceof OneOrMore) {
            all = ((OneOrMore) this).inner().alphabet();
        } else {
            all = ((ZeroOrOne) this).inner().alphabet();
        }
        return all;
    }

    /**
     * @param removed characters this expression must no longer match
     * @return an expression that matches what this one matches, except that {@code removed} characters are no longer
     *         accepted anywhere in it
     */
    default RegexNode without(CharSet removed) {
        if (this instanceof Literal) {
            String text = ((Literal) this).text();
            if (text.chars().noneMatch(removed::contains)) {
                return this;
            }
            List<RegexNode> parts = new java.util.ArrayList<>();
            for (char c : text.toCharArray()) {
                parts.add(new Chars(CharSet.ofChar(c).minus(removed)));
            }
            return new Sequence(parts);
        }
        if (this instanceof Chars) {
            return new Chars(((Chars) this).set().minus(removed));
        }
        if (this instanceof Sequence) {
            return new Sequence(((Sequence) this).parts().stream().map(p -> p.without(removed)).toList());
        }
        if (this instanceof Alternation) {
            return new Alternation(((Alternation) this).options().stream().map(p -> p.without(removed)).toList());
        }
        if (this instanceof ZeroOrMore) {
            return new ZeroOrMore(((ZeroOrMore) this).inner().without(removed));
        }
        if (this instanceof OneOrMore) {
            return new OneOrMore(((OneOrMore) this).inner().without(removed));
        }
        return new ZeroOrOne(((ZeroOrOne) this).inner().without(removed));
    }

    // ----- fluent factories ---------------------------------------------------------------------

    /** @return a literal */
    static RegexNode literal(String text) { return new Literal(text); }
    /** @return a character-set node */
    static RegexNode set(CharSet set) { return new Chars(set); }
    /** @return a concatenation */
    static RegexNode seq(RegexNode... parts) { return new Sequence(List.of(parts)); }
    /** @return an alternation */
    static RegexNode alt(RegexNode... options) { return new Alternation(List.of(options)); }
    /** @return {@code inner*} */
    static RegexNode star(RegexNode inner) { return new ZeroOrMore(inner); }
    /** @return {@code inner+} */
    static RegexNode plus(RegexNode inner) { return new OneOrMore(inner); }
    /** @return {@code inner?} */
    static RegexNode opt(RegexNode inner) { return new ZeroOrOne(inner); }
}
