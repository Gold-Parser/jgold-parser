package com.goldparser.lsp.analysis;

/**
 * One definition of a grammar.
 *
 * @param kind      what it defines
 * @param tokenFrom index of its first token in {@link GrammarIndex#tokens()}
 * @param tokenTo   index after its last token
 * @param span      from the first to the last character of its tokens (comments in between included)
 */
public record Statement(StatementKind kind, int tokenFrom, int tokenTo, TextSpan span) {
}
