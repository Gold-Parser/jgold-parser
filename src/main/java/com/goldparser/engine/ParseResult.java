package com.goldparser.engine;

import java.util.Optional;

/** Outcome of {@link LalrParser#parse(CharSequence)}. */
public sealed interface ParseResult {

    /**
     * The input is a sentence of the language.
     *
     * @param root the reduction of the start symbol
     */
    record Accepted(Reduction root) implements ParseResult { }

    /**
     * The input was rejected.
     *
     * @param error why
     */
    record Rejected(ParseError error) implements ParseResult { }

    /** @return {@code true} for {@link Accepted} */
    default boolean isAccepted() {
        return this instanceof Accepted;
    }

    /** @return the root reduction if accepted, otherwise empty */
    default Optional<Reduction> reduction() {
        return this instanceof Accepted a ? Optional.of(a.root()) : Optional.empty();
    }

    /**
     * @return the root reduction
     * @throws ParseException if the input was rejected
     */
    default Reduction orElseThrow() {
        return switch (this) {
            case Accepted a -> a.root();
            case Rejected r -> throw new ParseException(r.error());
        };
    }
}
