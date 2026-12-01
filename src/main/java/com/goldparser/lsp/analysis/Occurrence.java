package com.goldparser.lsp.analysis;

/**
 * A name written in the grammar, at its definition or at a use.
 *
 * @param kind        what is named
 * @param name        the name as written, without brackets
 * @param key         its identity, see {@link NameKey}
 * @param token       the whole written form, {@code <Name>} with brackets
 * @param nameSpan    just the name, without brackets and surrounding white space
 * @param declaration whether the name is defined here
 * @param literal     whether it is a quoted literal ({@code 'if'}) used as a terminal
 * @param statement   index of the definition it is in
 */
public record Occurrence(NameKind kind, String name, String key, TextSpan token, TextSpan nameSpan,
                         boolean declaration, boolean literal, int statement) {
}
