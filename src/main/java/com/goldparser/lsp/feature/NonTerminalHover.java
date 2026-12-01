package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.FirstFollow;
import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKey;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.Rule;
import java.util.ArrayList;
import java.util.List;

/** A nonterminal: its rules, where it is used, FIRST and FOLLOW. */
final class NonTerminalHover implements OccurrenceHover {
    @Override
    public NameKind kind() {
        return NameKind.NONTERMINAL;
    }

    @Override
    public String markdown(Analysis a, Occurrence name) {
        GrammarIndex index = a.index();
        List<Rule> rules = index.rulesOf(name.key());
        String title = "**<" + name.name() + ">** — nonterminal";
        if (rules.isEmpty()) {
            return title + "\n\nNot defined by any rule. Uses: " + index.usesOf(kind(), name.key()).size() + ".";
        }
        boolean start = index.startSymbol().map(s -> NameKey.of(s).equals(name.key())).orElse(false);
        List<String> sources = new ArrayList<>();
        for (Rule r : rules) {
            sources.add(index.sourceOf(index.statements().get(r.statement())));
        }
        FirstFollow ff = a.firstFollow();
        return title + (start ? " (start symbol)" : "") + "\n\n" + Markdown.code(String.join("\n", sources))
                + "\n\n" + Markdown.count(rules.size(), "rule", "rules") + " · "
                + Markdown.count(index.usesOf(kind(), name.key()).size(), "use", "uses")
                + " · nullable: " + (ff.nullable(name.name()) ? "yes" : "no")
                + "\n\n**FIRST** " + Markdown.codeList(ff.first(name.name()))
                + "\n\n**FOLLOW** " + Markdown.codeList(ff.follow(name.name()));
    }
}
