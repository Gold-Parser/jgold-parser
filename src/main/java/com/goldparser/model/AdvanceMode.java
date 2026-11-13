package com.goldparser.model;

/** How a lexical group consumes its content. */
public enum AdvanceMode {
    /** One whole DFA token at a time. */
    TOKEN,
    /** One character at a time (the default). */
    CHARACTER
}
