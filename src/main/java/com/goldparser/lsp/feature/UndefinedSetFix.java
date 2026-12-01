package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Undefined set {X}": use a similar set, or define the set above the line that uses it. */
final class UndefinedSetFix implements QuickFix {
    private static final Pattern MESSAGE = Pattern.compile("^Undefined set \\{(.*)}$");

    @Override
    public List<Fix> fixes(Analysis a, Diagnostic problem) {
        Matcher m = MESSAGE.matcher(problem.message());
        if (!m.matches() || !problem.hasLocation()) {
            return List.of();
        }
        Optional<Occurrence> use = a.index().occurrenceAt(problem.position().offset());
        if (use.isEmpty() || use.get().kind() != NameKind.SET) {
            return List.of();
        }
        String name = m.group(1).strip();
        List<String> known = new ArrayList<>(a.index().namesOf(NameKind.SET));
        known.addAll(PredefinedCharSets.names());
        List<Fix> out = new ArrayList<>();
        List<String> similar = EditDistance.closest(name, known);
        for (int i = 0; i < similar.size(); i++) {
            out.add(new Fix("Change to `{" + similar.get(i) + "}`",
                    List.of(new Edit(use.get().nameSpan(), similar.get(i))), i == 0));
        }
        int line = a.lines().position(a.index().statements().get(use.get().statement()).span().start()).line();
        out.add(new Fix("Define set `{" + name + "}`",
                List.of(Edit.insert(a.lines().lineStart(line), "{" + name + "} = []\n")), similar.isEmpty()));
        return out;
    }
}
