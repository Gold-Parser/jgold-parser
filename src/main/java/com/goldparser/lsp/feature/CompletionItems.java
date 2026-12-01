package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.protocol.LspJson;
import java.util.Map;

/** Builds LSP {@code CompletionItem}s that replace the text typed so far. */
final class CompletionItems {
    static final int PROPERTY = 10;
    static final int VALUE = 12;
    static final int KEYWORD = 14;
    static final int SNIPPET = 15;
    static final int ENUM_MEMBER = 20;
    static final int CLASS = 7;
    static final int STRUCT = 22;

    private CompletionItems() { }

    /** @return an item showing {@code label} that inserts {@code newText} over the typed prefix */
    static Map<String, Object> item(CompletionContext c, String label, int kind, String detail, String newText) {
        return build(c, label, kind, detail, newText, 1);
    }

    /** @return like {@link #item}, with {@code newText} a snippet ({@code $1}, {@code ${2:name}}, {@code $0}) */
    static Map<String, Object> snippet(CompletionContext c, String label, String detail, String newText) {
        return build(c, label, SNIPPET, detail, newText, 2);
    }

    private static Map<String, Object> build(CompletionContext c, String label, int kind, String detail,
                                             String newText, int format) {
        TextSpan span = c.replace();
        Map<String, Object> item = Json.object("label", label, "kind", kind,
                "textEdit", LspJson.textEdit(c.analysis().lines(), span, newText),
                "insertTextFormat", format);
        if (detail != null && !detail.isEmpty()) {
            item.put("detail", detail);
        }
        return item;
    }
}
