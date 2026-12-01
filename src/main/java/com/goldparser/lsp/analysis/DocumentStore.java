package com.goldparser.lsp.analysis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The documents the client has open, with their latest text. Safe to use from several threads. */
public final class DocumentStore {
    private final Map<String, Document> documents = new LinkedHashMap<>();

    /**
     * Stores the text of a document, replacing an earlier one.
     *
     * @return the stored document
     */
    public synchronized Document put(String uri, int version, String text) {
        Document d = new Document(uri, version, new Analysis(text));
        documents.put(uri, d);
        return d;
    }

    /** Forgets a document. */
    public synchronized void remove(String uri) {
        documents.remove(uri);
    }

    /** @return the document, if it is open */
    public synchronized Optional<Document> get(String uri) {
        return Optional.ofNullable(documents.get(uri));
    }

    /** @return the open documents, in the order they were opened */
    public synchronized List<Document> all() {
        return new ArrayList<>(documents.values());
    }
}
