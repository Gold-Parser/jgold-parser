package com.goldparser.inspect.flags;

/** A property of a rule that matters to a parser engine. */
public enum RuleFlag {
    EMPTY("EMPTY"),
    TRIMMABLE("TRIMMABLE (a single nonterminal)"),
    LEFT_RECURSIVE("LEFT-RECURSIVE"),
    RIGHT_RECURSIVE("RIGHT-RECURSIVE");

    private final String description;

    RuleFlag(String description) {
        this.description = description;
    }

    /** @return the flag as shown in a report */
    public String description() {
        return description;
    }
}
