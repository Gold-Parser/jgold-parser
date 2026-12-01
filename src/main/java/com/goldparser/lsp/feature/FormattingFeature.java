package com.goldparser.lsp.feature;

import com.goldparser.format.GrammarFormatter;
import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.protocol.LspJson;
import java.util.List;

/** {@code textDocument/formatting}: the same formatter as {@code fmt}. */
public final class FormattingFeature {
    private FormattingFeature() { }

    /** @return one edit that replaces the whole text, or none if it is already formatted */
    public static List<Object> format(Document doc) {
        String text = doc.analysis().text();
        String formatted = GrammarFormatter.format(text, GrammarFormatter.detectEol(text));
        if (formatted.equals(text)) {
            return List.of();
        }
        return List.of(LspJson.textEdit(doc.analysis().lines(), new TextSpan(0, text.length()), formatted));
    }
}
