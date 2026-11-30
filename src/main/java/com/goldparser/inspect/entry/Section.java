package com.goldparser.inspect.entry;

/** The kinds of record a table file holds, in the order a grouped report lists them. */
public enum Section {
    SUMMARY("Table counts"),
    PARAMETERS("Parameters / properties"),
    SYMBOLS("Symbols"),
    GROUPS("Lexical groups"),
    CHARSETS("Character sets"),
    RULES("Rules"),
    DFA("DFA states"),
    LALR("LALR states"),
    INITIAL("Initial states"),
    OTHER("Other records");

    private final String title;

    Section(String title) {
        this.title = title;
    }

    /** @return the heading of the section in a report */
    public String title() {
        return title;
    }
}
