package com.goldparser.lsp.analysis;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.lint.SourceLinter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Runs the grammar tools over a grammar text, the way {@code compile} and {@code lint} do: syntax errors,
 * compilation errors and, for a grammar that compiles, the lint warnings; plus the parser's own warnings.
 */
public final class GrammarChecker {
    private GrammarChecker() { }

    /**
     * @param source the text of a {@code .grm} file
     * @return what is wrong with it, in source order (findings without a location last)
     */
    public static List<Diagnostic> check(String source) {
        MetaLanguageParser parser = new MetaLanguageParser();
        List<Diagnostic> out = new ArrayList<>();
        try {
            GrammarDefinition definition = parser.parse(source);
            out.addAll(ParseDiagnostics.warnings(parser.warnings()));
            out.addAll(SourceLinter.lint(definition, Set.of()));
        } catch (GrammarSyntaxException e) {
            out.addAll(ParseDiagnostics.of(e));
            out.addAll(ParseDiagnostics.warnings(parser.warnings()));
        } catch (GrammarCompilationException e) {
            out.addAll(ParseDiagnostics.of(e));
        } catch (RuntimeException e) {
            out.add(Diagnostic.error("Internal error while checking the grammar: " + e));
        }
        out.sort(Comparator.comparingInt(d -> d.hasLocation() ? d.position().offset() : Integer.MAX_VALUE));
        return out;
    }
}
