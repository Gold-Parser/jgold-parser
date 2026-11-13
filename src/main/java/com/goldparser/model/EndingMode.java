package com.goldparser.model;

/** What happens to a group's end symbol. */
public enum EndingMode {
    /** The end symbol is left in the input (line groups default to this). */
    OPEN,
    /** The end symbol is consumed as part of the group (block groups default to this). */
    CLOSED
}
