package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.DiagnosticOutput;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.generator.ConflictResolutionStrategy;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.DfaTableBuilder;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.dot.LalrDot;
import com.goldparser.dot.LexerDot;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.LexerNfa;
import com.goldparser.generator.NfaCapturingDfaBuilder;
import com.goldparser.generator.LalrOneTableBuilder;
import com.goldparser.generator.MinimizingDfaTableBuilder;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.generator.SubsetConstructionDfaBuilder;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.io.EgtSerializationStrategy;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.io.SerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * {@code compile}: GOLD {@code .grm} grammar to compiled tables ({@code .cgt}, {@code .egt} or {@code .json}).
 * {@link #gold()} gives the {@code gold} variant: the same command with GOLD imitation and the {@code shift} conflict policy always on.
 */
public final class CompileCommand implements Command {
    private static final String DEFAULT_FORMAT = "cgt";

    private final SerializationRegistry formats;
    private final Variant variant;

    /** Creates the command with the built-in table formats. */
    public CompileCommand() {
        this(SerializationRegistry.withDefaults());
    }

    /** @param formats the table formats this command can write */
    public CompileCommand(SerializationRegistry formats) {
        this(formats, Variant.STANDARD);
    }

    private CompileCommand(SerializationRegistry formats, Variant variant) {
        this.formats = formats;
        this.variant = variant;
    }

    /** @return the {@code gold} command: {@code compile} that always imitates GOLD, without {@code --gold} and {@code --conflicts} */
    public static CompileCommand gold() {
        return gold(SerializationRegistry.withDefaults());
    }

    /**
     * @param formats the table formats the command can write
     * @return the {@code gold} command
     */
    public static CompileCommand gold(SerializationRegistry formats) {
        return new CompileCommand(formats, Variant.GOLD);
    }

    /** What sets {@code compile} and {@code gold} apart: name, and which options they accept. */
    private enum Variant {
        STANDARD("compile", "Compile a GOLD .grm grammar to a .cgt|.egt file", true, "strict"),
        GOLD("gold", "Compile a GOLD .grm grammar GOLD-style (compile --gold --conflicts shift)", false, "shift");

        private final String commandName;
        private final String description;
        private final boolean configurable;   // accepts --gold and --conflicts
        private final String conflictPolicy;  // used when --conflicts is absent or not accepted

        Variant(String commandName, String description, boolean configurable, String conflictPolicy) {
            this.commandName = commandName;
            this.description = description;
            this.configurable = configurable;
            this.conflictPolicy = conflictPolicy;
        }

        Set<String> valueOptions() {
            return configurable ? Set.of("-o", "--output", "--conflicts", "--format") : Set.of("-o", "--output", "--format");
        }

        Set<String> flags() {
            Set<String> common = Set.of("-v", "--verbose", "--minimize", "--json-diagnostics", "--dot");
            if (!configurable) {
                return common;
            }
            Set<String> all = new java.util.HashSet<>(common);
            all.add("--gold");
            return Set.copyOf(all);
        }
    }

    @Override
    public String name() {
        return variant.commandName;
    }

    @Override
    public String description() {
        return variant.description;
    }

    @Override
    public String help() {
        return """
                Usage: %1$s %2$s <grammar.grm> [options]

                Compiles a GOLD meta-language grammar into DFA and LALR(1) tables and writes them as a
                Compiled Grammar Table (.cgt, GOLD v1.0), Enhanced Grammar Tables (.egt, GOLD v5.0) or
                JSON (.json) file.
                {{gold-intro}}

                Options:
                  -o, --output <file>    Output file. Its extension selects the format (.cgt, .egt or .json).
                                         Default: the grammar name with the extension of the chosen format.
                  --format <name>        cgt, egt or json. Overrides the extension of --output and names the
                                         default output file. Default: cgt, unless --output says otherwise.
                {{conflicts}}
                  --minimize             Merge lexer DFA states that cannot be told apart. The lexer behaves exactly
                                         the same (including where it reports errors) with a smaller table.
                  --json-diagnostics     Report errors and warnings on standard error as one line of JSON
                                         ({"file":..., "diagnostics":[{severity, message, position, end, expected,
                                         labels}]}) for editors and IDEs, instead of text. Lines and columns are
                                         one-based, offsets zero-based, "end" exclusive.
                  --dot                 Write Graphviz DOT diagrams: the lexer's NFA ('<output>.nfa.dot') and DFA
                                        ('<output>.dfa.dot', start state marked, accepting states named by their
                                        terminal) and the LALR state graph ('<output>.lalr.dot': shift and goto
                                        edges, reduce rules in boxes with their lookaheads)
                {{gold}}
                  -v, --verbose          Report each compilation stage
                  -h, --help             Show this help

                Errors in the grammar are reported with the offending source line underlined; the grammar parser
                keeps going after an error, so one run lists the problems of several definitions.

                Exit codes: 0 success, 1 compilation failed, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM, name())
                .replace("{{gold-intro}}\n", variant.configurable ? "" : GOLD_INTRO)
                .replace("{{conflicts}}\n", variant.configurable ? CONFLICTS_HELP : "")
                .replace("{{gold}}\n", variant.configurable ? GOLD_HELP : "");
    }

    private static final String GOLD_INTRO = """

            The output imitates GOLD's: symbols sorted like GOLD Parser Builder, DFA states numbered depth first
            and, for .egt, GOLD's property records. Use generated constants instead of fixed indices: renaming
            or adding symbols or rules changes the numbers. LALR conflicts are settled with the 'shift' policy:
            shift beats reduce; the earlier production wins reduce/reduce.
            This is 'compile --gold --conflicts shift'; --gold and --conflicts are not available.
            """;

    private static final String CONFLICTS_HELP = """
              --conflicts <policy>   How to settle LALR conflicts (default: strict)
                                       strict  every conflict is an error, as in GOLD
                                       shift   shift beats reduce; earlier production wins reduce/reduce
            """;

    private static final String GOLD_HELP = """
              --gold                Imitate GOLD's output as closely as possible
                                     Sorts the symbol table like GOLD Parser Builder (end of file, error, noise,
                                     groups, terminals, nonterminals; each sorted by name, case-insensitively,
                                     with '-' before '('), numbers the DFA states depth first, and for .egt
                                     writes GOLD's property records. Rules keep their order in the grammar.
                                     Use generated constants instead of fixed indices: renaming or adding
                                     symbols or rules changes the numbers.
            """;

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, variant.valueOptions(), variant.flags());
        Path input = Path.of(parsed.singlePositional("grammar file"));
        Optional<Path> explicitOutput = parsed.value("-o", "--output").map(Path::of);
        SerializationStrategy format = chooseFormat(explicitOutput, parsed.value("--format"));
        Path output = explicitOutput.orElseGet(() -> defaultOutput(input, format));
        ConflictResolutionStrategy strategy = strategy(parsed.value("--conflicts").orElse(variant.conflictPolicy));
        boolean verbose = parsed.flag("-v", "--verbose");
        boolean gold = !variant.configurable || parsed.flag("--gold");
        SerializationStrategy writer = gold && format instanceof EgtSerializationStrategy egt
                ? egt.withGoldProperties() : format;

        boolean json = parsed.flag("--json-diagnostics");

        String source = com.goldparser.format.TextFile.readSource(input);
        List<Diagnostic> warnings = new ArrayList<>();
        DfaTableBuilder dfaBuilder = new SubsetConstructionDfaBuilder(gold);
        if (parsed.flag("--minimize")) {
            dfaBuilder = new MinimizingDfaTableBuilder(dfaBuilder);
        }
        NfaCapturingDfaBuilder nfaCapture = new NfaCapturingDfaBuilder(dfaBuilder);
        dfaBuilder = nfaCapture;
        CompiledGrammar grammar;
        MetaLanguageParser metaParser = new MetaLanguageParser().goldConventions(gold);
        try {
            GrammarDefinition definition = metaParser.parse(source);
            warnings.addAll(0, ParseDiagnostics.warnings(metaParser.warnings()));
            grammar = GrammarCompiler.builder()
                    .dfaBuilder(dfaBuilder)
                    .conflictStrategy(strategy)
                    .requireStartSymbol(true)
                    .goldOrder(gold)
                    .lalrBuilder(new LalrOneTableBuilder(gold))
                    .listener(new ConsoleListener(out, warnings, verbose))
                    .build()
                    .compile(definition);
        } catch (GrammarSyntaxException e) {
            List<Diagnostic> all = new ArrayList<>(ParseDiagnostics.warnings(metaParser.warnings()));
            all.addAll(ParseDiagnostics.of(e));
            return fail(all, input, source, json, err);
        } catch (GrammarCompilationException e) {
            List<Diagnostic> all = new ArrayList<>(warnings);
            all.addAll(ParseDiagnostics.of(e));
            return fail(all, input, source, json, err);
        }
        report(warnings, input, source, json, err);

        Files.write(output, writer.toBytes(grammar));
        if (parsed.flag("--dot")) {
            writeDiagrams(output, grammar, nfaCapture.nfa().orElseThrow(), out);
        }
        out.println("Wrote " + output + " (" + grammar.symbols().size() + " symbols, "
                + grammar.productions().size() + " productions, " + grammar.dfaStates().size() + " DFA states, "
                + grammar.lalrStates().size() + " LALR states)");
        return ExitCodes.OK;
    }

    /** Writes {@code <output>.nfa.dot}, {@code .dfa.dot} and {@code .lalr.dot}; {@code <output>} has no extension. */
    private static void writeDiagrams(Path output, CompiledGrammar grammar, LexerNfa nfa, PrintStream out)
            throws IOException {
        String file = output.getFileName().toString();
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        writeDiagram(output.resolveSibling(base + ".nfa.dot"), LexerDot.nfa(nfa), out);
        writeDiagram(output.resolveSibling(base + ".dfa.dot"), LexerDot.dfa(grammar), out);
        writeDiagram(output.resolveSibling(base + ".lalr.dot"), LalrDot.render(grammar), out);
    }

    private static void writeDiagram(Path target, String dot, PrintStream out) throws IOException {
        Files.writeString(target, dot, StandardCharsets.UTF_8);
        out.println("Wrote " + target);
    }

    private static int fail(List<Diagnostic> diagnostics, Path input, String source, boolean json, PrintStream err) {
        report(diagnostics, input, source, json, err);
        return ExitCodes.FAILURE;
    }

    /** Prints diagnostics to {@code err}: underlined source text, or one line of JSON. */
    private static void report(List<Diagnostic> diagnostics, Path input, String source, boolean json,
                               PrintStream err) {
        if (!diagnostics.isEmpty()) {
            err.print(DiagnosticOutput.render(diagnostics, input.toString(), source, json));
        }
    }

    /** {@code --format} wins; otherwise the extension of {@code --output}; otherwise CGT. */
    private SerializationStrategy chooseFormat(Optional<Path> output, Optional<String> formatOption) {
        if (formatOption.isPresent()) {
            return formats.forExtension(formatOption.get()).orElseThrow(() -> new UsageException(
                    "Unknown format '" + formatOption.get() + "' (use " + String.join(", ", formats.supportedExtensions()) + ")"));
        }
        if (output.isPresent()) {
            String name = output.get().getFileName().toString();
            int dot = name.lastIndexOf('.');
            return (dot < 0 ? Optional.<SerializationStrategy>empty() : formats.forExtension(name.substring(dot + 1)))
                    .orElseThrow(() -> new UsageException("Cannot tell the output format from '" + name
                            + "': name it .cgt or .egt, or pass --format"));
        }
        return formats.forExtension(DEFAULT_FORMAT).orElseThrow();
    }

    private static ConflictResolutionStrategy strategy(String name) {
        switch (name) {
            case "strict": return new StrictConflictStrategy();
            case "shift": return new ShiftOverReduceStrategy();
            default: throw new UsageException("Unknown conflict policy '" + name + "' (use strict or shift)");
        }
    }

    private static Path defaultOutput(Path input, SerializationStrategy format) {
        String file = input.getFileName().toString();
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        return input.toAbsolutePath().getParent().resolve(base + "." + format.fileExtension());
    }

    /** Prints warnings (and, when verbose, stages and resolved conflicts) while compiling. */
    private static final class ConsoleListener implements GenerationListener {
        private final PrintStream out;
        private final List<Diagnostic> warnings;
        private final boolean verbose;

        ConsoleListener(PrintStream out, List<Diagnostic> warnings, boolean verbose) {
            this.out = out;
            this.warnings = warnings;
            this.verbose = verbose;
        }

        @Override
        public void stageCompleted(String stage, String summary) {
            if (verbose || stage.equals(MinimizingDfaTableBuilder.STAGE)) {   // the result of --minimize is always shown
                out.println(stage + ": " + summary);
            }
        }

        @Override
        public void warning(String message) {
            warnings.add(Diagnostic.warning(message));
        }

        @Override
        public void warning(String message, com.goldparser.engine.Position start, com.goldparser.engine.Position end) {
            warnings.add(start == null ? Diagnostic.warning(message) : Diagnostic.warning(message, start, end));
        }

        @Override
        public void conflictResolved(com.goldparser.generator.Conflict conflict,
                                     com.goldparser.generator.Resolution.Choose choice) {
            if (verbose) {
                out.println(conflict.describe() + "\n    -> resolved: " + choice.reason());
            }
        }
    }
}
