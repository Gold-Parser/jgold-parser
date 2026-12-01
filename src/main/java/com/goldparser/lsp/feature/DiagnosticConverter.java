package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.Label;
import com.goldparser.diagnostic.Severity;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.protocol.LspJson;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Turns the grammar tools' {@link Diagnostic}s into LSP diagnostics ({@code textDocument/publishDiagnostics}). */
public final class DiagnosticConverter {
    /** The {@code source} shown next to every diagnostic. */
    public static final String SOURCE = "gold";

    private DiagnosticConverter() { }

    /**
     * @param uri      the document
     * @param analysis its analysis
     * @return the LSP diagnostics for its problems
     */
    public static List<Object> convert(String uri, Analysis analysis) {
        List<Object> out = new ArrayList<>();
        for (Diagnostic d : analysis.diagnostics()) {
            out.add(convert(uri, analysis, d));
        }
        return out;
    }

    /** @return the LSP diagnostic for one of the analysis's problems */
    public static Map<String, Object> convert(String uri, Analysis analysis, Diagnostic d) {
        Map<String, Object> lsp = Json.object(
                "range", LspJson.range(analysis.lines(), spanOf(analysis, d)),
                "severity", d.severity() == Severity.ERROR ? 1 : 2,
                "source", SOURCE,
                "message", d.message());
        if (d.code() != null) {
            lsp.put("code", d.code());
        }
        List<Object> related = related(uri, analysis, d);
        if (!related.isEmpty()) {
            lsp.put("relatedInformation", related);
        }
        return lsp;
    }

    /**
     * @return where a diagnostic is shown: its own span (widened to one character if empty); a finding without a
     *         location goes to the start symbol property when it is about the start symbol, else to the first line
     */
    public static TextSpan spanOf(Analysis analysis, Diagnostic d) {
        int length = analysis.text().length();
        if (d.hasLocation()) {
            int start = Math.min(d.position().offset(), length);
            int end = Math.min(Math.max(d.end().offset(), start), length);
            if (start == end) {
                return end < length ? new TextSpan(start, end + 1) : new TextSpan(Math.max(0, start - 1), end);
            }
            return new TextSpan(start, end);
        }
        if (d.message().startsWith("Start symbol")) {
            for (Occurrence o : analysis.index().occurrences()) {
                if (o.kind() == NameKind.NONTERMINAL && !o.declaration()
                        && analysis.index().statements().get(o.statement()).kind()
                        == com.goldparser.lsp.analysis.StatementKind.PARAMETER) {
                    return o.token();
                }
            }
        }
        return new TextSpan(0, analysis.lines().lineEnd(0));
    }

    private static List<Object> related(String uri, Analysis analysis, Diagnostic d) {
        List<Object> out = new ArrayList<>();
        for (Label l : d.labels()) {
            if (!l.primary() && !l.text().isEmpty()) {
                int start = Math.min(l.start().offset(), analysis.text().length());
                int end = Math.min(Math.max(l.end().offset(), start), analysis.text().length());
                out.add(Json.object("location", LspJson.location(uri, analysis.lines(), new TextSpan(start, end)),
                        "message", l.text()));
            }
        }
        return out;
    }
}
