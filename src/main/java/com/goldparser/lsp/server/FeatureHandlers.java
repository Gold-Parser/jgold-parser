package com.goldparser.lsp.server;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.DocumentStore;
import com.goldparser.lsp.analysis.LineIndex;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.feature.CompletionFeature;
import com.goldparser.lsp.feature.DefinitionFeature;
import com.goldparser.lsp.feature.FormattingFeature;
import com.goldparser.lsp.feature.HoverFeature;
import com.goldparser.lsp.feature.QuickFixFeature;
import com.goldparser.lsp.feature.ReferencesFeature;
import com.goldparser.lsp.feature.RenameFeature;
import com.goldparser.lsp.feature.SemanticTokensFeature;
import com.goldparser.lsp.feature.SymbolFeature;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.lsp.rpc.ErrorCodes;
import com.goldparser.lsp.rpc.RequestHandler;
import com.goldparser.lsp.rpc.RpcConnection;
import com.goldparser.lsp.rpc.RpcException;
import java.util.List;

/** Connects the language features to their LSP requests. */
final class FeatureHandlers {
    private final DocumentStore store;
    private final Lifecycle lifecycle;
    private final RpcConnection connection;

    FeatureHandlers(DocumentStore store, Lifecycle lifecycle, RpcConnection connection) {
        this.store = store;
        this.lifecycle = lifecycle;
        this.connection = connection;
    }

    void register() {
        at("textDocument/definition", t -> DefinitionFeature.definition(t.doc(), t.offset()), List.of());
        connection.onRequest("textDocument/references", lifecycle.guardRequest(params -> Target.of(store, params)
                .map(t -> (Object) ReferencesFeature.references(t.doc(), t.offset(),
                        params.object("context").bool("includeDeclaration", true)))
                .orElse(List.of())));
        at("textDocument/prepareRename", t -> RenameFeature.prepare(t.doc(), t.offset()), null);
        connection.onRequest("textDocument/rename", lifecycle.guardRequest(params -> Target.of(store, params)
                .map(t -> (Object) RenameFeature.rename(t.doc(), t.offset(),
                        params.string("newName").orElseThrow(() -> new RpcException(ErrorCodes.INVALID_PARAMS,
                                "newName is missing"))))
                .orElseThrow(() -> new RpcException(ErrorCodes.REQUEST_FAILED, "The document is not open"))));
        at("textDocument/completion", t -> CompletionFeature.complete(t.doc(), t.offset()), List.of());
        at("textDocument/hover", t -> HoverFeature.hover(t.doc(), t.offset()), null);
        connection.onRequest("textDocument/codeAction", lifecycle.guardRequest(params -> Target.document(store, params)
                .map(d -> (Object) QuickFixFeature.actions(d, range(d, params.object("range"))))
                .orElse(List.of())));
        document("textDocument/documentSymbol", SymbolFeature::documentSymbols, List.of());
        document("textDocument/formatting", FormattingFeature::format, List.of());
        document("textDocument/semanticTokens/full", SemanticTokensFeature::full, null);
        connection.onRequest("textDocument/semanticTokens/range", lifecycle.guardRequest(params ->
                Target.document(store, params)
                        .map(d -> (Object) SemanticTokensFeature.range(d, range(d, params.object("range"))))
                        .orElse(null)));
        connection.onRequest("workspace/symbol", lifecycle.guardRequest(params ->
                SymbolFeature.workspaceSymbols(store.all(), params.string("query").orElse(""))));
    }

    /** Registers a request about a cursor position; {@code fallback} answers when the document is not open. */
    private void at(String method, java.util.function.Function<Target, Object> feature, Object fallback) {
        RequestHandler handler = params -> Target.of(store, params).map(feature).orElse(fallback);
        connection.onRequest(method, lifecycle.guardRequest(handler));
    }

    /** Registers a request about a whole document. */
    private void document(String method, java.util.function.Function<Document, Object> feature, Object fallback) {
        RequestHandler handler = params -> Target.document(store, params).map(feature).orElse(fallback);
        connection.onRequest(method, lifecycle.guardRequest(handler));
    }

    private static TextSpan range(Document d, JsonObject range) {
        LineIndex lines = d.analysis().lines();
        int start = offset(lines, range.object("start"));
        int end = offset(lines, range.object("end"));
        return new TextSpan(Math.min(start, end), Math.max(start, end));
    }

    private static int offset(LineIndex lines, JsonObject position) {
        return lines.offset(position.integer("line").orElse(0), position.integer("character").orElse(0));
    }
}
