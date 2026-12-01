package com.goldparser.lint;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.model.CompiledGrammar;
import java.util.List;
import java.util.Set;

/** Lints a grammar definition: compiles it (settling conflicts in favour of shift, to get a table) and runs the checks. */
public final class SourceLinter {
    private SourceLinter() { }

    /**
     * @param definition a parsed grammar
     * @param skipped    checks not to run
     * @return the findings, in source order
     * @throws GrammarCompilationException if the grammar does not compile for a reason other than conflicts
     */
    public static List<Diagnostic> lint(GrammarDefinition definition, Set<LintCheck> skipped) {
        List<GrammarCompilationException.Problem> conflicts = List.of();
        CompiledGrammar grammar;
        try {
            grammar = compiler(false).compile(definition);
        } catch (GrammarCompilationException e) {
            if (e.details().isEmpty() || e.details().stream().anyMatch(p -> p.conflict() == null)) {
                throw e;
            }
            conflicts = e.details();
            grammar = compiler(true).compile(definition);
        }
        return new GrammarLinter(grammar, definition, conflicts, skipped).run();
    }

    private static GrammarCompiler compiler(boolean lenient) {
        return GrammarCompiler.builder().requireStartSymbol(true)
                .conflictStrategy(lenient ? new ShiftOverReduceStrategy() : new StrictConflictStrategy())
                .build();
    }
}
