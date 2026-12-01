package com.goldparser.lsp.server;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.DocumentStore;
import com.goldparser.lsp.json.JsonObject;
import java.util.Optional;

/**
 * The document and cursor a request is about.
 *
 * @param doc    the open document
 * @param offset the cursor as a character offset
 */
record Target(Document doc, int offset) {

    /** @return the target of a request with {@code textDocument} and {@code position}, if the document is open */
    static Optional<Target> of(DocumentStore store, JsonObject params) {
        return document(store, params).map(d -> {
            JsonObject p = params.object("position");
            return new Target(d, d.analysis().lines().offset(p.integer("line").orElse(0),
                    p.integer("character").orElse(0)));
        });
    }

    /** @return the open document a request names in {@code textDocument} */
    static Optional<Document> document(DocumentStore store, JsonObject params) {
        return params.object("textDocument").string("uri").flatMap(store::get);
    }
}
