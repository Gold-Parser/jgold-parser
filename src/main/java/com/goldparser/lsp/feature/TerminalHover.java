package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.StatementKind;
import java.util.ArrayList;
import java.util.List;

/** A terminal: its definition and attributes, or a note that it is an implicit literal. */
final class TerminalHover implements OccurrenceHover {
    @Override
    public NameKind kind() {
        return NameKind.TERMINAL;
    }

    @Override
    public String markdown(Analysis a, Occurrence name) {
        GrammarIndex index = a.index();
        List<Occurrence> all = index.occurrencesOf(kind(), name.key());
        int uses = (int) all.stream().filter(o -> !o.declaration()
                && index.statements().get(o.statement()).kind() == StatementKind.RULE).count();
        List<String> sources = new ArrayList<>();
        for (Occurrence o : all) {
            StatementKind sk = index.statements().get(o.statement()).kind();
            if (sk == StatementKind.TERMINAL && o.declaration() || sk == StatementKind.ATTRIBUTE) {
                sources.add(index.sourceOf(index.statements().get(o.statement())));
            }
        }
        if (sources.isEmpty()) {
            return "**" + name.name() + "** — implicit literal terminal\n\nNo definition: it matches the text `"
                    + name.name() + "` exactly. Uses: " + uses + ".";
        }
        boolean group = all.stream().anyMatch(o -> o.declaration() && GrammarIndex.isGroupTerminal(o.key()));
        return "**" + name.name() + "** — " + (group ? "lexical group terminal" : "terminal") + "\n\n"
                + Markdown.code(String.join("\n", sources)) + "\n\n" + Markdown.count(uses, "use", "uses")
                + " in rules";
    }
}
