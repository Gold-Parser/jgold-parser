package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.protocol.LspJson;
import java.util.List;

/** {@code textDocument/definition}: where the name under the cursor is defined (all rules of a nonterminal). */
public final class DefinitionFeature {
    private DefinitionFeature() { }

    /**
     * @param doc    the document
     * @param offset the cursor
     * @return the locations of the definitions; empty if the cursor is not on a name or the name has none
     */
    public static List<Object> definition(Document doc, int offset) {
        var index = doc.analysis().index();
        return index.occurrenceAt(offset)
                .map(o -> index.declarations(o.kind(), o.key()).stream()
                        .map(d -> (Object) LspJson.location(doc.uri(), doc.analysis().lines(), d.nameSpan()))
                        .toList())
                .orElse(List.of());
    }
}
