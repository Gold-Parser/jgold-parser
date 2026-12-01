package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.protocol.LspJson;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** {@code textDocument/documentSymbol} and {@code workspace/symbol}. */
public final class SymbolFeature {
    private SymbolFeature() { }

    /** @return {@code DocumentSymbol}s: every parameter, set, terminal and rule of the document */
    public static List<Object> documentSymbols(Document doc) {
        List<Object> out = new ArrayList<>();
        for (OutlineEntry e : Outline.entries(doc.analysis())) {
            out.add(Json.object("name", e.name(), "detail", e.detail(), "kind", e.kind(),
                    "range", LspJson.range(doc.analysis().lines(), e.span()),
                    "selectionRange", LspJson.range(doc.analysis().lines(), e.nameSpan())));
        }
        return out;
    }

    /**
     * @param documents the open grammars
     * @param query     what the user typed; its characters must appear in a symbol's name in that order
     * @return {@code SymbolInformation}s for the matching symbols
     */
    public static List<Object> workspaceSymbols(List<Document> documents, String query) {
        List<Object> out = new ArrayList<>();
        for (Document doc : documents) {
            for (OutlineEntry e : Outline.entries(doc.analysis())) {
                if (matches(e.name(), query)) {
                    Map<String, Object> info = Json.object("name", e.name(), "kind", e.kind(),
                            "location", LspJson.location(doc.uri(), doc.analysis().lines(), e.nameSpan()),
                            "containerName", fileName(doc.uri()));
                    out.add(info);
                }
            }
        }
        return out;
    }

    private static boolean matches(String name, String query) {
        String n = name.toLowerCase(Locale.ROOT);
        int at = 0;
        for (char c : query.toLowerCase(Locale.ROOT).toCharArray()) {
            at = n.indexOf(c, at);
            if (at < 0) {
                return false;
            }
            at++;
        }
        return true;
    }

    private static String fileName(String uri) {
        int slash = uri.lastIndexOf('/');
        return slash < 0 ? uri : uri.substring(slash + 1);
    }
}
