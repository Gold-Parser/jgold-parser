package com.goldparser.engine;

import java.util.List;

/** Thrown by {@link ParseResult#orElseThrow()} for a rejected parse. */
public class ParseException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient List<ParseError> errors;

    /** @param error the underlying error */
    public ParseException(ParseError error) {
        this(List.of(error));
    }

    /** @param errors every error found, at least one */
    public ParseException(List<ParseError> errors) {
        super(describe(errors));
        this.errors = List.copyOf(errors);
    }

    private static String describe(List<ParseError> errors) {
        ParseError first = errors.get(0);
        String text = first.position() + ": " + first.message();
        return errors.size() == 1 ? text : text + " (and " + (errors.size() - 1) + " more)";
    }

    /** @return the first error */
    public ParseError error() {
        return errors.get(0);
    }

    /** @return all errors, in input order */
    public List<ParseError> errors() {
        return errors;
    }
}
