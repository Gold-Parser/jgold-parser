package com.goldparser.lsp.server;

import com.goldparser.lsp.feature.SemanticTokensFeature;
import com.goldparser.lsp.json.Json;
import java.util.List;
import java.util.Map;

/** The result of {@code initialize}: what the server can do. */
final class Capabilities {
    private Capabilities() { }

    static Map<String, Object> initializeResult() {
        Map<String, Object> capabilities = Json.object(
                "textDocumentSync", Json.object("openClose", true, "change", 1, "save", Json.object()),
                "definitionProvider", true,
                "referencesProvider", true,
                "renameProvider", Json.object("prepareProvider", true),
                "completionProvider", Json.object("triggerCharacters", List.of("<", "{", "\"", "'")),
                "codeActionProvider", Json.object("codeActionKinds", List.of("quickfix")),
                "hoverProvider", true,
                "documentSymbolProvider", true,
                "workspaceSymbolProvider", true,
                "documentFormattingProvider", true,
                "semanticTokensProvider", Json.object("legend", SemanticTokensFeature.legend(),
                        "full", true, "range", true));
        return Json.object("capabilities", capabilities,
                "serverInfo", Json.object("name", ServerInfo.NAME, "version", ServerInfo.VERSION));
    }
}
