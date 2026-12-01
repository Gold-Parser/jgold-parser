package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.LinePosition;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.json.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** {@code textDocument/semanticTokens/full} and {@code .../range}: names, literals, operators and comments. */
public final class SemanticTokensFeature {
    private SemanticTokensFeature() { }

    /** @return {@code SemanticTokensLegend} for the server capabilities */
    public static Map<String, Object> legend() {
        return Json.object("tokenTypes", SemanticTokenLegend.types(), "tokenModifiers",
                SemanticTokenLegend.modifiers());
    }

    /** @return {@code SemanticTokens} for the whole document */
    public static Map<String, Object> full(Document doc) {
        return encode(doc.analysis(), null);
    }

    /** @return {@code SemanticTokens} for the tokens that overlap a span */
    public static Map<String, Object> range(Document doc, TextSpan span) {
        return encode(doc.analysis(), span);
    }

    private static Map<String, Object> encode(Analysis a, TextSpan only) {
        List<Integer> data = new ArrayList<>();
        int previousLine = 0;
        int previousChar = 0;
        for (SemanticToken t : SemanticTokenCollector.collect(a)) {
            if (only != null && !t.span().overlaps(only)) {
                continue;
            }
            LinePosition from = a.lines().position(t.span().start());
            LinePosition to = a.lines().position(t.span().end());
            for (int line = from.line(); line <= to.line(); line++) {
                int start = line == from.line() ? from.character() : 0;
                int end = line == to.line() ? to.character() : a.lines().lineEnd(line) - a.lines().lineStart(line);
                if (end <= start) {
                    continue;
                }
                data.add(line - previousLine);
                data.add(line == previousLine ? start - previousChar : start);
                data.add(end - start);
                data.add(t.type());
                data.add(t.modifiers());
                previousLine = line;
                previousChar = start;
            }
        }
        return Json.object("data", data);
    }
}
