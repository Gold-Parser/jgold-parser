package com.goldparser.lsp.feature;

import com.goldparser.grammar.MetaToken;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.SetEvaluator;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.model.CharSet;
import java.util.Optional;

/** Character codes {@code {#65 .. #70}}, {@code {&41}} and set literals {@code [abc]}: the characters they stand for. */
final class CharacterCodeHover {
    /** The hovered text and its explanation. */
    record Result(TextSpan span, String markdown) { }

    private CharacterCodeHover() { }

    static Optional<Result> at(Analysis a, int offset) {
        for (MetaToken t : a.index().tokens()) {
            TextSpan span = new TextSpan(t.start().offset(), t.end().offset());
            if (!span.covers(offset)) {
                continue;
            }
            Optional<CharSet> chars = switch (t.kind()) {
                case SETREF -> isCodeList(t.text()) ? new SetEvaluator(a.index()).reference(t.text())
                        : Optional.empty();
                case SETLIT -> Optional.of(CharSet.of(t.text()));
                default -> Optional.empty();
            };
            return chars.map(c -> new Result(span, "**Characters** — " + Markdown.count(c.size(), "character",
                    "characters") + "\n\n" + CharacterNames.list(c)));
        }
        return Optional.empty();
    }

    private static boolean isCodeList(String inner) {
        String s = inner.strip();
        return s.startsWith("#") || s.startsWith("&");
    }
}
