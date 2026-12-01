package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.protocol.LspJson;
import java.util.List;

/** {@code textDocument/references}: every definition and use of the name under the cursor. */
public final class ReferencesFeature {
    private ReferencesFeature() { }

    /**
     * @param doc                the document
     * @param offset             the cursor
     * @param includeDeclaration whether definitions are listed too
     * @return the locations; empty if the cursor is not on a name
     */
    public static List<Object> references(Document doc, int offset, boolean includeDeclaration) {
        var index = doc.analysis().index();
        return index.occurrenceAt(offset)
                .map(o -> index.occurrencesOf(o.kind(), o.key()).stream()
                        .filter(r -> includeDeclaration || !r.declaration())
                        .map(r -> (Object) LspJson.location(doc.uri(), doc.analysis().lines(), r.nameSpan()))
                        .toList())
                .orElse(List.of());
    }
}
