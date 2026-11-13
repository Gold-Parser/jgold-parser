package com.goldparser.model;

/** Kinds of LALR table entries, with the GOLD numeric codes. */
public enum LalrActionType {
    SHIFT(1), REDUCE(2), GOTO(3), ACCEPT(4);

    private final int code;

    LalrActionType(int code) {
        this.code = code;
    }

    /** @return CGT numeric code */
    public int code() {
        return code;
    }

    /** @return the type for a code @throws IllegalArgumentException if unknown */
    public static LalrActionType fromCode(int code) {
        for (LalrActionType t : values()) {
            if (t.code == code) {
                return t;
            }
        }
        throw new IllegalArgumentException("Unknown LALR action code: " + code);
    }
}
