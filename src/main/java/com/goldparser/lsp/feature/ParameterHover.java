package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.ParameterDocs;

/** A grammar parameter such as {@code "Start Symbol"}: what it does and the values it takes. */
final class ParameterHover implements OccurrenceHover {
    @Override
    public NameKind kind() {
        return NameKind.PARAMETER;
    }

    @Override
    public String markdown(Analysis a, Occurrence name) {
        String current = Markdown.code(a.index().sourceOf(a.index().statements().get(name.statement())));
        return ParameterDocs.find(name.name()).map(p -> "**\"" + p.name() + "\"** — grammar parameter\n\n"
                + p.description()
                + (p.values().isEmpty() ? "" : "\n\nValues: " + Markdown.codeList(p.values()))
                + "\n\n" + current)
                .orElse("**\"" + name.name() + "\"** — not a parameter GOLD knows; it is ignored.\n\n" + current);
    }
}
