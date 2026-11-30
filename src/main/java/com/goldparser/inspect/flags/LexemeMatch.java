package com.goldparser.inspect.flags;

/**
 * A terminal that matches exactly one text.
 *
 * @param symbol the terminal's symbol index
 * @param text   the only text it matches
 */
public record LexemeMatch(int symbol, String text) { }
