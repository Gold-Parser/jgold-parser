package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Nonterminal '<X>' is used in a rule but is never defined": use a similar name, or add a rule for it. */
final class UndefinedNonTerminalFix implements QuickFix {
    private static final Pattern MESSAGE = Pattern.compile("^Nonterminal '<(.*)>' is used in a rule but is never defined$");

    @Override
    public List<Fix> fixes(Analysis a, Diagnostic problem) {
        Matcher m = MESSAGE.matcher(problem.message());
        if (!m.matches() || !problem.hasLocation()) {
            return List.of();
        }
        Optional<Occurrence> use = a.index().occurrenceAt(problem.position().offset());
        if (use.isEmpty() || use.get().kind() != NameKind.NONTERMINAL) {
            return List.of();
        }
        String name = m.group(1);
        List<Fix> out = new ArrayList<>();
        List<String> similar = EditDistance.closest(name, a.index().namesOf(NameKind.NONTERMINAL));
        for (int i = 0; i < similar.size(); i++) {
            out.add(new Fix("Change to `<" + similar.get(i) + ">`",
                    List.of(new Edit(use.get().nameSpan(), similar.get(i))), i == 0));
        }
        String text = a.text();
        String lead = text.isEmpty() || text.endsWith("\n\n") ? "" : text.endsWith("\n") ? "\n" : "\n\n";
        out.add(new Fix("Define rule `<" + name + ">`",
                List.of(Edit.insert(text.length(), lead + "<" + name + "> ::= <>\n")), similar.isEmpty()));
        return out;
    }
}
