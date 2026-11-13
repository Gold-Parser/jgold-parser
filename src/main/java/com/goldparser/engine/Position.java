package com.goldparser.engine;

/**
 * A location in the input.
 *
 * @param offset zero-based character offset
 * @param line   one-based line
 * @param column one-based column
 */
public record Position(int offset, int line, int column) {
    @Override
    public String toString() {
        return line + ":" + column;
    }
}
