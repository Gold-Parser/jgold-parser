package com.goldparser.engine;

/** Thrown by {@link ParseResult#orElseThrow()} for a rejected parse. */
public class ParseException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient ParseError error;

    /** @param error the underlying error */
    public ParseException(ParseError error) {
        super(error.message());
        this.error = error;
    }

    /** @return the structured error */
    public ParseError error() {
        return error;
    }
}
