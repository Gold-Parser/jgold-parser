package com.goldparser.lsp.server;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.DocumentStore;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.lsp.rpc.RpcConnection;
import java.util.List;

/** {@code textDocument/didOpen}, {@code didChange}, {@code didClose} and {@code didSave}. */
final class DocumentHandlers {
    private final DocumentStore store;
    private final DiagnosticsPublisher diagnostics;

    DocumentHandlers(DocumentStore store, DiagnosticsPublisher diagnostics) {
        this.store = store;
        this.diagnostics = diagnostics;
    }

    void register(RpcConnection connection, Lifecycle lifecycle) {
        connection.onNotification("textDocument/didOpen", lifecycle.guardNotification(this::opened));
        connection.onNotification("textDocument/didChange", lifecycle.guardNotification(this::changed));
        connection.onNotification("textDocument/didClose", lifecycle.guardNotification(this::closed));
    }

    private void opened(JsonObject params) {
        JsonObject d = params.object("textDocument");
        String uri = d.string("uri").orElse(null);
        if (uri != null) {
            diagnostics.schedule(store.put(uri, d.integer("version").orElse(0), d.string("text").orElse("")));
        }
    }

    /** The server asks for full-text synchronisation, so the last change holds the whole new text. */
    private void changed(JsonObject params) {
        JsonObject d = params.object("textDocument");
        List<JsonObject> changes = params.objects("contentChanges");
        String uri = d.string("uri").orElse(null);
        if (uri != null && !changes.isEmpty()) {
            String text = changes.get(changes.size() - 1).string("text").orElse("");
            Document doc = store.put(uri, d.integer("version").orElse(0), text);
            diagnostics.schedule(doc);
        }
    }

    private void closed(JsonObject params) {
        params.object("textDocument").string("uri").ifPresent(uri -> {
            store.remove(uri);
            diagnostics.clear(uri);
        });
    }
}
