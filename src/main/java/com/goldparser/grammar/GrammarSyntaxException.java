package com.goldparser.grammar;

/** Thrown when GOLD meta-language source cannot be parsed or a definition is inconsistent. */
public class GrammarSyntaxException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int line;

    /**
     * @param message problem description
     * @param line    1-based source line, or 0 if unknown
     */
    public GrammarSyntaxException(String message, int line) {
        super(line > 0 ? "line " + line + ": " + message : message);
        this.line = line;
    }

    /** @return the 1-based line, or 0 if unknown */
    public int line() {
        return line;
    }
}
