package com.goldparser.lsp.analysis;

/**
 * A place in a text the way LSP counts: zero-based line, zero-based UTF-16 character in the line.
 *
 * @param line      zero-based line
 * @param character zero-based character
 */
public record LinePosition(int line, int character) {
}
