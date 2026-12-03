package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.generator.ConflictResolutionStrategy;
import com.goldparser.generator.DfaTableBuilder;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.LalrOneTableBuilder;
import com.goldparser.generator.LexerNfa;
import com.goldparser.generator.MinimizingDfaTableBuilder;
import com.goldparser.generator.NfaCapturingDfaBuilder;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.generator.SubsetConstructionDfaBuilder;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.model.CompiledGrammar;
import java.util.List;
import java.util.Optional;

/**
 * Compiles {@code .grm} source text into a {@link CompiledGrammar}. This is the pipeline shared by the commands
 * that start from a grammar source ({@code compile}, {@code skeleton}): meta-language parsing, DFA construction
 * (optionally minimized), LALR(1) construction and conflict settling, with or without GOLD imitation.
 * One instance compiles one source; afterwards it also reports what the run produced besides the grammar.
 */
final class GrammarSourceCompiler {
    /** Help for {@code --minimize}, shared by every command that accepts it. */
    static final String MINIMIZE_HELP = """
              --minimize             Merge lexer DFA states that cannot be told apart. The lexer behaves exactly
                                     the same (including where it reports errors) with a smaller table.
            """;

    /** Help for {@code --gold}, shared by every command that accepts it. */
    static final String GOLD_HELP = """
              --gold                 Imitate GOLD's output as closely as possible
                                     Sorts the symbol table like GOLD Parser Builder (end of file, error, noise,
                                     groups, terminals, nonterminals; each sorted by name, case-insensitively,
                                     with '-' before '('), numbers the DFA states depth first, and for .egt
                                     writes GOLD's property records. Rules keep their order in the grammar.
                                     Use generated constants instead of fixed indices: renaming or adding
                                     symbols or rules changes the numbers.
            """;

    private final boolean gold;
    private final ConflictResolutionStrategy conflicts;
    private final NfaCapturingDfaBuilder nfaCapture;
    private final MetaLanguageParser parser;

    /**
     * @param gold      imitate GOLD (symbol order, depth-first DFA numbering, GOLD conventions)
     * @param minimize  merge indistinguishable lexer DFA states
     * @param conflicts how LALR conflicts are settled
     */
    GrammarSourceCompiler(boolean gold, boolean minimize, ConflictResolutionStrategy conflicts) {
        this.gold = gold;
        this.conflicts = conflicts;
        DfaTableBuilder dfa = new SubsetConstructionDfaBuilder(gold);
        this.nfaCapture = new NfaCapturingDfaBuilder(minimize ? new MinimizingDfaTableBuilder(dfa) : dfa);
        this.parser = new MetaLanguageParser().goldConventions(gold);
    }

    /**
     * @param name {@code strict} or {@code shift}
     * @return the conflict strategy of that name
     * @throws UsageException for any other name
     */
    static ConflictResolutionStrategy conflictStrategy(String name) {
        switch (name) {
            case "strict": return new StrictConflictStrategy();
            case "shift": return new ShiftOverReduceStrategy();
            default: throw new UsageException("Unknown conflict policy '" + name + "' (use strict or shift)");
        }
    }

    /**
     * @param source   the grammar source text
     * @param listener told about stages, warnings and resolved conflicts
     * @return the compiled grammar
     * @throws GrammarSyntaxException      if the source is not a valid grammar
     * @throws GrammarCompilationException if the grammar cannot be compiled
     */
    CompiledGrammar compile(String source, GenerationListener listener) {
        var definition = parser.parse(source);
        return GrammarCompiler.builder()
                .dfaBuilder(nfaCapture)
                .conflictStrategy(conflicts)
                .requireStartSymbol(true)
                .goldOrder(gold)
                .lalrBuilder(new LalrOneTableBuilder(gold))
                .listener(listener)
                .build()
                .compile(definition);
    }

    /** @return the warnings of the meta-language parser, available after {@link #compile} succeeded or failed */
    List<Diagnostic> parserWarnings() {
        return ParseDiagnostics.warnings(parser.warnings());
    }

    /** @return the lexer NFA of the last successful {@link #compile} */
    Optional<LexerNfa> nfa() {
        return nfaCapture.nfa();
    }
}
