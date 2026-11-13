package com.goldparser.model;

/**
 * Descriptive grammar properties.
 *
 * @param name          grammar name
 * @param version       grammar version
 * @param author        grammar author
 * @param about         short description
 * @param caseSensitive whether the lexer is case sensitive
 */
public record GrammarProperties(String name, String version, String author, String about, boolean caseSensitive) {
    public GrammarProperties {
        name = name == null ? "" : name;
        version = version == null ? "" : version;
        author = author == null ? "" : author;
        about = about == null ? "" : about;
    }
}
