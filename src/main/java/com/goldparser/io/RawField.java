package com.goldparser.io;

/**
 * One typed field of a record as stored in the file.
 *
 * @param kind  {@code 'E'} empty, {@code 'b'} byte, {@code 'B'} boolean, {@code 'I'} integer, {@code 'S'} string
 * @param value the value: null, Integer, Boolean or String
 */
public record RawField(char kind, Object value) {
    /** @return the value as it is shown in a raw dump */
    public String describe() {
        return switch (kind) {
            case 'E' -> "(empty)";
            case 'S' -> "\"" + value + "\"";
            default -> String.valueOf(value);
        };
    }
}
