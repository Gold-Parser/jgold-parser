package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.TextSpan;

/**
 * What the cursor is completing.
 *
 * @param type      the kind of thing expected
 * @param analysis  the document
 * @param replace   the typed prefix, which a chosen item replaces
 * @param statement the definition the cursor is in
 * @param closed    whether the closing character ({@code >}, {@code }}, a quote) already follows the cursor
 * @param quoted    for a parameter value: whether the opening quote has been typed
 */
record CompletionContext(Type type, Analysis analysis, TextSpan replace, EnclosingStatement statement,
                         boolean closed, boolean quoted) {

    /** The places completion is offered. */
    enum Type {
        /** Inside the quotes of a parameter name. */
        PARAMETER_NAME,
        /** After the {@code =} of a parameter. */
        PARAMETER_VALUE,
        /** After {@code <}. */
        NONTERMINAL_NAME,
        /** After {@code {} in a set expression or terminal. */
        SET_NAME,
        /** Where an attribute name goes inside {@code @= { }}. */
        ATTRIBUTE_KEY,
        /** Where an attribute value goes inside {@code @= { }}. */
        ATTRIBUTE_VALUE,
        /** In the body of a rule. */
        RULE_BODY,
        /** After the {@code =} of a terminal or set definition. */
        TERMINAL_BODY,
        /** At the start of a new definition. */
        STATEMENT_START,
        /** Nothing to offer. */
        NONE
    }

    /** @return the text typed so far */
    String prefix() {
        return replace.of(analysis.text());
    }
}
