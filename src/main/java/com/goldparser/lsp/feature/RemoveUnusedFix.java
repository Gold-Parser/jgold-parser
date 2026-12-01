package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.lint.LintCheck;
import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.analysis.Statement;
import com.goldparser.lsp.analysis.StatementKind;
import com.goldparser.lsp.analysis.TextSpan;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Removes the definitions of an unused terminal or an unreachable nonterminal (the lint warnings). */
final class RemoveUnusedFix implements QuickFix {
    @Override
    public List<Fix> fixes(Analysis a, Diagnostic problem) {
        if (problem.code() == null || !problem.hasLocation()) {
            return List.of();
        }
        boolean terminal = problem.code().equals(LintCheck.UNUSED_TERMINAL.id());
        boolean nonTerminal = problem.code().equals(LintCheck.UNREACHABLE.id());
        if (!terminal && !nonTerminal) {
            return List.of();
        }
        Optional<Occurrence> at = a.index().occurrenceAt(problem.position().offset());
        NameKind kind = terminal ? NameKind.TERMINAL : NameKind.NONTERMINAL;
        if (at.isEmpty() || at.get().kind() != kind || !at.get().declaration()) {
            return List.of();
        }
        List<Edit> edits = new ArrayList<>();
        for (Occurrence o : a.index().occurrencesOf(kind, at.get().key())) {
            Statement s = a.index().statements().get(o.statement());
            boolean definition = o.declaration() && (s.kind() == StatementKind.TERMINAL || s.kind() == StatementKind.RULE);
            boolean attributes = terminal && s.kind() == StatementKind.ATTRIBUTE;
            if (definition || attributes) {
                edits.add(Edit.delete(wholeLines(a, s.span())));
            }
        }
        String what = terminal ? "unused terminal `" + at.get().name() + "`"
                : "unreachable rule `<" + at.get().name() + ">`";
        return List.of(new Fix("Remove " + what, edits.stream().distinct().toList(), false));
    }

    /** The lines a definition is on, with the line break that ends the last one. */
    private static TextSpan wholeLines(Analysis a, TextSpan span) {
        int first = a.lines().position(span.start()).line();
        int last = a.lines().position(span.end()).line();
        return new TextSpan(a.lines().lineStart(first), a.lines().lineStart(last + 1));
    }
}
