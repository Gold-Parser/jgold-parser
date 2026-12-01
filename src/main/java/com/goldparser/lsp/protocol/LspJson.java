package com.goldparser.lsp.protocol;

import com.goldparser.lsp.analysis.LineIndex;
import com.goldparser.lsp.analysis.LinePosition;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.json.Json;
import java.util.Map;

/** Builds the small JSON structures of LSP (positions, ranges, locations, edits) from offsets and spans. */
public final class LspJson {
    private LspJson() { }

    /** @return an LSP {@code Position} */
    public static Map<String, Object> position(LinePosition p) {
        return Json.object("line", p.line(), "character", p.character());
    }

    /** @return an LSP {@code Range} covering a span of the text the line index was built from */
    public static Map<String, Object> range(LineIndex lines, TextSpan span) {
        return Json.object("start", position(lines.position(span.start())),
                "end", position(lines.position(span.end())));
    }

    /** @return an LSP {@code Location} */
    public static Map<String, Object> location(String uri, LineIndex lines, TextSpan span) {
        return Json.object("uri", uri, "range", range(lines, span));
    }

    /** @return an LSP {@code TextEdit} */
    public static Map<String, Object> textEdit(LineIndex lines, TextSpan span, String newText) {
        return Json.object("range", range(lines, span), "newText", newText);
    }
}
