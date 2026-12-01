package com.goldparser.lsp;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.testing.MiniTest;
import java.util.List;

/** The language server over the protocol: life cycle, errors, diagnostics and a few requests. */
public final class LspServerTest {
    private static final String URI = "file:///a.grm";
    private static final String BROKEN = "\"Start Symbol\" = <S>\n<S> ::= 'a' )\n";
    private static final String GOOD = "\"Start Symbol\" = <S>\n<S> ::= 'a'\n";

    private LspServerTest() { }

    private static JsonObject initialize(LspSession s) throws Exception {
        JsonObject r = s.request("initialize", Json.object("processId", null, "capabilities", Json.object()));
        s.notify("initialized", Json.object());
        return r;
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("lsp server");
        t.test("initialize announces the features", () -> {
            try (LspSession s = new LspSession()) {
                JsonObject caps = initialize(s).object("result").object("capabilities");
                for (String feature : List.of("definitionProvider", "referencesProvider", "hoverProvider",
                        "documentSymbolProvider", "workspaceSymbolProvider", "documentFormattingProvider")) {
                    check(caps.bool(feature, false), feature);
                }
                check(caps.object("renameProvider").bool("prepareProvider", false), "prepareRename");
                check(!caps.object("semanticTokensProvider").object("legend").strings("tokenTypes").isEmpty(),
                        "legend");
                eq(1, caps.object("textDocumentSync").integer("change").orElseThrow());
            }
        });
        t.test("a request before initialize is an error", () -> {
            try (LspSession s = new LspSession()) {
                eq(-32002, s.request("textDocument/hover", Json.object()).object("error").integer("code")
                        .orElseThrow());
            }
        });
        t.test("an unknown method is an error, an unknown notification is ignored", () -> {
            try (LspSession s = new LspSession()) {
                initialize(s);
                s.notify("$/whatever", Json.object());
                eq(-32601, s.request("foo/bar", Json.object()).object("error").integer("code").orElseThrow());
            }
        });
        t.test("invalid JSON is answered with a parse error", () -> {
            try (LspSession s = new LspSession()) {
                s.sendRaw("{\"INVALID\": }");
                eq(-32700, s.next().object("error").integer("code").orElseThrow());
            }
        });
        t.test("opening, fixing and closing a document publishes diagnostics", () -> {
            try (LspSession s = new LspSession()) {
                initialize(s);
                s.open(URI, BROKEN);
                JsonObject first = s.nextNotification("textDocument/publishDiagnostics").object("params");
                eq(URI, first.string("uri").orElseThrow());
                check(!first.objects("diagnostics").isEmpty(), "errors for the broken text");
                s.notify("textDocument/didChange", Json.object("textDocument", Json.object("uri", URI, "version", 2),
                        "contentChanges", List.of(Json.object("text", GOOD))));
                JsonObject second = s.nextNotification("textDocument/publishDiagnostics").object("params");
                eq(2, second.integer("version").orElseThrow());
                eq(0, second.objects("diagnostics").size());
                s.notify("textDocument/didClose", Json.object("textDocument", Json.object("uri", URI)));
                eq(0, s.nextNotification("textDocument/publishDiagnostics").object("params").objects("diagnostics")
                        .size());
            }
        });
        t.test("requests work on an open document and answer empty for one that is not open", () -> {
            try (LspSession s = new LspSession()) {
                initialize(s);
                s.open(URI, GOOD);
                JsonObject hover = s.request("textDocument/hover", Json.object("textDocument", LspSession.doc(URI),
                        "position", Json.object("line", 1, "character", 1)));
                check(hover.object("result").object("contents").string("value").orElseThrow().contains("nonterminal"),
                        "hover");
                JsonObject def = s.request("textDocument/definition", Json.object("textDocument",
                        LspSession.doc("file:///other.grm"), "position", Json.object("line", 0, "character", 0)));
                eq(List.of(), def.get("result"));
                JsonObject symbols = s.request("workspace/symbol", Json.object("query", "s"));
                check(!((List<?>) symbols.get("result")).isEmpty(), "workspace symbols");
            }
        });
        t.test("shutdown then exit ends with code 0; exit alone with code 1", () -> {
            try (LspSession s = new LspSession()) {
                initialize(s);
                eq(null, s.request("shutdown", Json.object()).get("result"));
                eq(-32600, s.request("textDocument/hover", Json.object()).object("error").integer("code")
                        .orElseThrow());
                s.notify("exit", Json.object());
                eq(0, s.waitForExit());
            }
            try (LspSession s = new LspSession()) {
                initialize(s);
                s.notify("exit", Json.object());
                eq(1, s.waitForExit());
            }
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
