package com.goldparser.inspect.entry;

/** How records of two files are paired when the files are compared. */
public enum MatchMode {
    /** By what identifies the record: a symbol's name and kind, a rule's text, a character set's ranges. */
    BY_NAME,
    /** By the record's index. */
    BY_INDEX
}
