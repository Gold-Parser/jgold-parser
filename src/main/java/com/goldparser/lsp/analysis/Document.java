package com.goldparser.lsp.analysis;

/**
 * An open document.
 *
 * @param uri      its URI
 * @param version  the client's version number of the text
 * @param analysis what is known about that text
 */
public record Document(String uri, int version, Analysis analysis) {
}
