package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.protocol.LspJson;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** {@code textDocument/hover}: rules, uses, FIRST/FOLLOW sets, set contents, character codes, parameter help. */
public final class HoverFeature {
    private static final List<OccurrenceHover> HOVERS = List.of(new NonTerminalHover(), new TerminalHover(),
            new SetHover(), new ParameterHover());

    private HoverFeature() { }

    /**
     * @param doc    the document
     * @param offset the cursor
     * @return a {@code Hover}, or {@code null} if there is nothing to say
     */
    public static Map<String, Object> hover(Document doc, int offset) {
        var a = doc.analysis();
        Optional<Occurrence> name = a.index().occurrenceAt(offset);
        if (name.isPresent()) {
            Occurrence o = name.get();
            for (OccurrenceHover h : HOVERS) {
                if (h.kind() == o.kind()) {
                    return result(doc, o.token(), h.markdown(a, o));
                }
            }
        }
        return CharacterCodeHover.at(a, offset).map(r -> result(doc, r.span(), r.markdown())).orElse(null);
    }

    private static Map<String, Object> result(Document doc, TextSpan span, String markdown) {
        return Json.object("contents", Json.object("kind", "markdown", "value", markdown),
                "range", LspJson.range(doc.analysis().lines(), span));
    }
}
