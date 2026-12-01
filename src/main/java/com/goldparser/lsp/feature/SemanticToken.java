package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.TextSpan;

/**
 * A classified piece of the text.
 *
 * @param span      where it is
 * @param type      a type constant of {@link SemanticTokenLegend}
 * @param modifiers modifier bits of {@link SemanticTokenLegend}
 */
record SemanticToken(TextSpan span, int type, int modifiers) {
}
