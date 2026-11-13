package com.goldparser.generator;

/** Kinds of LALR(1) table conflicts. */
public enum ConflictKind {
    /** A shift and at least one reduce compete for the same lookahead. */
    SHIFT_REDUCE,
    /** Two or more reductions compete for the same lookahead. */
    REDUCE_REDUCE
}
