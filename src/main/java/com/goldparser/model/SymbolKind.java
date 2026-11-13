package com.goldparser.model;

/**
 * Classification of a grammar symbol. The numeric codes are those used by the GOLD
 * Compiled Grammar Table (CGT) format, so tables stay interoperable.
 */
public enum SymbolKind {
    /** A grammar rule head ({@code <Expression>}). */
    NON_TERMINAL(0),
    /** A content terminal that is visible to the parser. */
    TERMINAL(1),
    /** A noise terminal (whitespace, comments); recognised by the lexer then discarded. */
    NOISE(2),
    /** End-of-input marker. */
    END_OF_FILE(3),
    /** Start symbol of a lexical group (for example {@code /*}). */
    GROUP_START(4),
    /** End symbol of a lexical group (for example <code>*&#47;</code>). */
    GROUP_END(5),
    /** Legacy CGT v1 "comment line" symbol; normalised to {@link #GROUP_START} on load. */
    COMMENT_LINE(6),
    /** Error marker produced by the lexer for unrecognised input. */
    ERROR(7);

    private final int code;

    SymbolKind(int code) {
        this.code = code;
    }

    /** @return the CGT numeric code of this kind */
    public int code() {
        return code;
    }

    /**
     * Looks a kind up by CGT code.
     *
     * @param code numeric code
     * @return the matching kind
     * @throws IllegalArgumentException if the code is unknown
     */
    public static SymbolKind fromCode(int code) {
        for (SymbolKind k : values()) {
            if (k.code == code) {
                return k;
            }
        }
        throw new IllegalArgumentException("Unknown symbol kind code: " + code);
    }
}
