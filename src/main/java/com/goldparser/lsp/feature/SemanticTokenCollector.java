package com.goldparser.lsp.feature;

import com.goldparser.grammar.MetaScanner;
import com.goldparser.grammar.MetaToken;
import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.StatementKind;
import com.goldparser.lsp.analysis.TextSpan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Classifies every token and comment of a grammar. */
final class SemanticTokenCollector {
    private static final Pattern ATTRIBUTE_ITEM = Pattern.compile("([A-Za-z]+)\\s*(=)\\s*([A-Za-z]+)?");

    private SemanticTokenCollector() { }

    static List<SemanticToken> collect(Analysis a) {
        GrammarIndex index = a.index();
        List<SemanticToken> out = new ArrayList<>();
        for (MetaToken t : index.tokens()) {
            TextSpan span = new TextSpan(t.start().offset(), t.end().offset());
            Occurrence name = index.occurrences().stream().filter(o -> o.token().covers(span.start()))
                    .findFirst().orElse(null);
            if (name != null) {
                out.add(named(a, t, span, name));
            } else {
                other(a, t, span, out);
            }
        }
        for (MetaScanner.Comment c : index.comments()) {
            out.add(new SemanticToken(new TextSpan(c.start().offset(), c.end().offset()),
                    SemanticTokenLegend.COMMENT, 0));
        }
        out.sort(Comparator.comparingInt(t -> t.span().start()));
        return out;
    }

    private static SemanticToken named(Analysis a, MetaToken t, TextSpan span, Occurrence o) {
        int modifiers = o.declaration() ? SemanticTokenLegend.DECLARATION : 0;
        int type = switch (o.kind()) {
            case NONTERMINAL -> SemanticTokenLegend.TYPE;
            case SET -> SemanticTokenLegend.STRUCT;
            case PARAMETER -> SemanticTokenLegend.PROPERTY;
            case TERMINAL -> terminalType(a, t, o);
        };
        if (o.kind() == NameKind.SET && a.index().declarations(NameKind.SET, o.key()).isEmpty()
                && PredefinedCharSets.find(o.name()).isPresent()) {
            modifiers |= SemanticTokenLegend.DEFAULT_LIBRARY;
        }
        return new SemanticToken(span, type, modifiers);
    }

    private static int terminalType(Analysis a, MetaToken t, Occurrence o) {
        if (t.kind() == MetaToken.Kind.STRING) {
            return SemanticTokenLegend.STRING;
        }
        boolean declared = !a.index().declarations(NameKind.TERMINAL, o.key()).isEmpty();
        boolean inRule = a.index().statements().get(o.statement()).kind() == StatementKind.RULE;
        return inRule && !declared ? SemanticTokenLegend.KEYWORD : SemanticTokenLegend.ENUM_MEMBER;
    }

    private static void other(Analysis a, MetaToken t, TextSpan span, List<SemanticToken> out) {
        switch (t.kind()) {
            case STRING -> out.add(new SemanticToken(span, SemanticTokenLegend.STRING, 0));
            case SETLIT -> out.add(new SemanticToken(span, SemanticTokenLegend.REGEXP, 0));
            case OP -> out.add(new SemanticToken(span, SemanticTokenLegend.OPERATOR, 0));
            case QUOTED -> out.add(new SemanticToken(span, SemanticTokenLegend.PROPERTY, 0));
            case NONTERM -> out.add(new SemanticToken(span, SemanticTokenLegend.OPERATOR, 0));
            case SETREF -> setReference(a, t, span, out);
            default -> { }
        }
    }

    /** {@code {#65}} is a number; the braces of {@code @= { Type = Noise }} hold attribute names and values. */
    private static void setReference(Analysis a, MetaToken t, TextSpan span, List<SemanticToken> out) {
        String inner = t.text().strip();
        if (inner.startsWith("#") || inner.startsWith("&")) {
            out.add(new SemanticToken(span, SemanticTokenLegend.NUMBER, 0));
            return;
        }
        String raw = span.of(a.text());
        Matcher m = ATTRIBUTE_ITEM.matcher(raw);
        while (m.find()) {
            out.add(new SemanticToken(new TextSpan(span.start() + m.start(1), span.start() + m.end(1)),
                    SemanticTokenLegend.PARAMETER, 0));
            if (m.group(3) != null) {
                out.add(new SemanticToken(new TextSpan(span.start() + m.start(3), span.start() + m.end(3)),
                        SemanticTokenLegend.KEYWORD, 0));
            }
        }
    }
}
