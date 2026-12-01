package com.goldparser.lsp.feature;

import com.goldparser.grammar.MetaToken;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.Rule;
import com.goldparser.lsp.analysis.Statement;
import com.goldparser.lsp.analysis.StatementKind;
import java.util.ArrayList;
import java.util.List;

/** The symbols of a grammar in source order, shared by the document and workspace symbol requests. */
final class Outline {
    private static final int PROPERTY = 7;
    private static final int FUNCTION = 12;
    private static final int CONSTANT = 14;
    private static final int STRUCT = 23;
    private static final int MAX_DETAIL = 60;

    private Outline() { }

    static List<OutlineEntry> entries(Analysis a) {
        GrammarIndex index = a.index();
        List<OutlineEntry> out = new ArrayList<>();
        for (Occurrence o : index.occurrences()) {
            if (!o.declaration()) {
                continue;
            }
            Statement s = index.statements().get(o.statement());
            switch (s.kind()) {
                case PARAMETER -> out.add(entry(o, s, "\"" + o.name() + "\"", PROPERTY, value(index, s)));
                case SET -> out.add(entry(o, s, "{" + o.name() + "}", STRUCT, value(index, s)));
                case TERMINAL -> out.add(entry(o, s, o.name(), CONSTANT, value(index, s)));
                case RULE -> out.add(entry(o, s, "<" + o.name() + ">", FUNCTION, alternatives(index, s)));
                default -> { }
            }
        }
        return out;
    }

    private static OutlineEntry entry(Occurrence o, Statement s, String name, int kind, String detail) {
        return new OutlineEntry(name, detail, kind, s.span(), o.nameSpan());
    }

    /** The definition's right-hand side on one line, cut short. */
    private static String value(GrammarIndex index, Statement s) {
        List<MetaToken> toks = index.tokensOf(s);
        StringBuilder sb = new StringBuilder();
        boolean afterEquals = false;
        for (MetaToken t : toks) {
            if (afterEquals) {
                sb.append(sb.length() > 0 ? " " : "").append(index.text(), t.start().offset(), t.end().offset());
            }
            afterEquals |= t.isOp("=");
        }
        return sb.length() <= MAX_DETAIL ? sb.toString() : sb.substring(0, MAX_DETAIL) + "…";
    }

    private static String alternatives(GrammarIndex index, Statement s) {
        return index.rules().stream().filter(r -> r.statement() == index.statements().indexOf(s)).findFirst()
                .map((Rule r) -> Markdown.count(r.alternatives().size(), "alternative", "alternatives"))
                .orElse("");
    }
}
