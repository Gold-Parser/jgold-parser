package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.protocol.LspJson;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** {@code textDocument/codeAction}: quick fixes for the problems at the cursor or in the selection. */
public final class QuickFixFeature {
    private static final List<QuickFix> FIXES = List.of(new MissingTokenFix(), new UndefinedNonTerminalFix(),
            new UndefinedSetFix(), new StartSymbolFix(), new RemoveUnusedFix());

    private QuickFixFeature() { }

    /**
     * @param doc   the document
     * @param range the selection or cursor
     * @return {@code CodeAction}s for the problems that overlap the range
     */
    public static List<Object> actions(Document doc, TextSpan range) {
        Analysis a = doc.analysis();
        List<Object> out = new ArrayList<>();
        for (Diagnostic d : a.diagnostics()) {
            TextSpan span = DiagnosticConverter.spanOf(a, d);
            if (span.start() > range.end() || range.start() > span.end()) {
                continue;
            }
            for (QuickFix quickFix : FIXES) {
                for (Fix fix : quickFix.fixes(a, d)) {
                    out.add(action(doc, d, fix));
                }
            }
        }
        return out;
    }

    private static Map<String, Object> action(Document doc, Diagnostic d, Fix fix) {
        List<Object> edits = fix.edits().stream()
                .map(e -> (Object) LspJson.textEdit(doc.analysis().lines(), e.span(), e.newText())).toList();
        return Json.object("title", fix.title(), "kind", "quickfix",
                "diagnostics", List.of(DiagnosticConverter.convert(doc.uri(), doc.analysis(), d)),
                "isPreferred", fix.preferred(),
                "edit", Json.object("changes", Json.object(doc.uri(), edits)));
    }
}
