package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.TextSpan;

/**
 * One symbol of a grammar: a parameter, set, terminal or rule.
 *
 * @param name      the name as shown
 * @param detail    a short description of its definition
 * @param kind      the LSP {@code SymbolKind}
 * @param span      the whole definition
 * @param nameSpan  the name in the definition
 */
record OutlineEntry(String name, String detail, int kind, TextSpan span, TextSpan nameSpan) {
}
