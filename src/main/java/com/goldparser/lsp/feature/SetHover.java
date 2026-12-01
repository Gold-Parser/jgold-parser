package com.goldparser.lsp.feature;

import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.inspect.table.CharSetFormatter;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.SetEvaluator;
import com.goldparser.model.CharSet;
import java.util.List;
import java.util.Optional;

/** A character set: its definition, size, ranges and first characters. */
final class SetHover implements OccurrenceHover {
    @Override
    public NameKind kind() {
        return NameKind.SET;
    }

    @Override
    public String markdown(Analysis a, Occurrence name) {
        GrammarIndex index = a.index();
        List<Occurrence> declarations = index.declarations(kind(), name.key());
        Optional<CharSet> chars = new SetEvaluator(index).named(name.name());
        int uses = index.usesOf(kind(), name.key()).size();
        String title = "**{" + name.name() + "}** — "
                + (declarations.isEmpty() ? PredefinedCharSets.find(name.name()).isPresent()
                        ? "predefined character set" : "undefined character set" : "character set");
        StringBuilder sb = new StringBuilder(title);
        if (!declarations.isEmpty()) {
            sb.append("\n\n").append(Markdown.code(index.sourceOf(index.statements()
                    .get(declarations.get(declarations.size() - 1).statement()))));
        }
        chars.ifPresent(c -> sb.append("\n\n").append(Markdown.count(c.size(), "character", "characters"))
                .append(": `").append(CharSetFormatter.shortened().format(c)).append("`")
                .append("\n\n").append(CharacterNames.list(c)));
        if (!declarations.isEmpty() || chars.isPresent()) {
            sb.append("\n\n").append(Markdown.count(uses, "use", "uses"));
        }
        return sb.toString();
    }
}
