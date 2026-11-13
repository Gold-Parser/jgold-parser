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
        return switch (this) {
            case Literal l -> true;
            case Sequence s -> s.parts().stream().allMatch(RegexNode::isLiteral);
            default -> false;
        };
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
