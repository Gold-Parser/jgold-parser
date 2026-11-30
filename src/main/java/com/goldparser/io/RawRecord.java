package com.goldparser.io;

import java.util.List;

/**
 * One record of a table file: its type letter and the fields after it. The typed accessors throw
 * {@link IllegalArgumentException} when a field is missing or has another type, which is how a decoder notices a
 * malformed record.
 *
 * @param number the 1-based position of the record in the file
 * @param offset the byte position at which the record starts
 * @param type   the record's type letter
 * @param fields the fields after the type letter
 */
public record RawRecord(int number, int offset, char type, List<RawField> fields) {
    /** @return the number of fields after the type letter */
    public int size() {
        return fields.size();
    }

    /**
     * @param k field position
     * @return the field as an integer
     */
    public int integer(int k) {
        return (Integer) value(k, Integer.class);
    }

    /**
     * @param k field position
     * @return the field as a string
     */
    public String string(int k) {
        return (String) value(k, String.class);
    }

    /**
     * @param k field position
     * @return the field as a boolean
     */
    public boolean bool(int k) {
        return (Boolean) value(k, Boolean.class);
    }

    private Object value(int k, Class<?> type) {
        if (k < 0 || k >= fields.size() || !type.isInstance(fields.get(k).value())) {
            throw new IllegalArgumentException("field " + k + " of record '" + type() + "' is not a "
                    + type.getSimpleName().toLowerCase());
        }
        return fields.get(k).value();
    }
}
