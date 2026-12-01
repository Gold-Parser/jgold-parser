package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.StatementKind;
import java.util.ArrayList;
import java.util.List;

/** A start symbol that no rule defines, or none at all. */
final class StartSymbolFix implements QuickFix {
    private static final String NO_START_SYMBOL = "No start symbol specified";
    private static final String UNDEFINED_PREFIX = "Start symbol <";

    @Override
    public List<Fix> fixes(Analysis a, Diagnostic problem) {
        if (problem.message().equals(NO_START_SYMBOL)) {
            return a.index().rules().isEmpty() ? List.of() : List.of(add(a));
        }
        if (problem.message().startsWith(UNDEFINED_PREFIX)) {
            return replace(a);
        }
        return List.of();
    }

    /** "Start Symbol" = the first rule's head, written above that rule. */
    private static Fix add(Analysis a) {
        String head = a.index().rules().get(0).head();
        int line = a.lines().position(a.index().statements().get(a.index().rules().get(0).statement())
                .span().start()).line();
        return new Fix("Set the start symbol to `<" + head + ">`",
                List.of(Edit.insert(a.lines().lineStart(line), "\"Start Symbol\" = <" + head + ">\n\n")), true);
    }

    private static List<Fix> replace(Analysis a) {
        Occurrence use = null;
        for (Occurrence o : a.index().occurrences()) {
            if (o.kind() == NameKind.NONTERMINAL && !o.declaration()
                    && a.index().statements().get(o.statement()).kind() == StatementKind.PARAMETER) {
                use = o;
            }
        }
        if (use == null) {
            return List.of();
        }
        List<String> all = a.index().namesOf(NameKind.NONTERMINAL);
        List<String> candidates = new ArrayList<>(EditDistance.closest(use.name(), all));
        all.stream().filter(n -> !candidates.contains(n)).limit(Math.max(0, 3 - candidates.size()))
                .forEach(candidates::add);
        List<Fix> out = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            out.add(new Fix("Set the start symbol to `<" + candidates.get(i) + ">`",
                    List.of(new Edit(use.token(), "<" + candidates.get(i) + ">")), i == 0));
        }
        return out;
    }
}
