package com.goldparser.engine;

import java.util.List;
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
     * The input was rejected. The parser recovers after an error and goes on, so several errors may be reported.
     *
     * @param errors every error found, in input order; never empty
     */
    record Rejected(List<ParseError> errors) implements ParseResult {
        public Rejected {
            errors = List.copyOf(errors);
            if (errors.isEmpty()) {
                throw new IllegalArgumentException("A rejected parse has at least one error");
            }
        }

        /** @param error the only error */
        public Rejected(ParseError error) {
            this(List.of(error));
        }

        /** @return the first error */
        public ParseError error() {
            return errors.get(0);
        }
    }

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
        if (this instanceof Accepted a) {
            return a.root();
        }
        throw new ParseException(((Rejected) this).errors());
    }
}
