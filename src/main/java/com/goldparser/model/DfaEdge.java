package com.goldparser.model;

/**
 * A DFA transition.
 *
 * @param charSetIndex index into the grammar's character set table
 * @param target       index of the target DFA state
 */
public record DfaEdge(int charSetIndex, int target) {
}
