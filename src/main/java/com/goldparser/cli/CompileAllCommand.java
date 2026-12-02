package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.diagnostic.TextDiagnosticRenderer;
import com.goldparser.engine.Position;
import com.goldparser.format.TextFile;
import com.goldparser.generator.Conflict;
import com.goldparser.generator.ConflictResolutionStrategy;
import com.goldparser.generator.DfaTableBuilder;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.LalrOneTableBuilder;
import com.goldparser.generator.MinimizingDfaTableBuilder;
import com.goldparser.generator.Resolution;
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
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/** {@code compile-all}: compiles every {@code .grm} grammar below a folder and writes a report. */
public final class CompileAllCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-d", "--dir", "-o", "--out", "-f", "--format",
            "-c", "--out-dir", "--conflicts");
    private static final Set<String> FLAGS = Set.of("-v", "--verbose", "--minimize", "--gold");

    private final SerializationRegistry formats;

    /** Creates the command with the built-in table formats. */
    public CompileAllCommand() {
        this(SerializationRegistry.withDefaults());
    }

    /** @param formats the table formats this command can write */
    public CompileAllCommand(SerializationRegistry formats) {
        this.formats = formats;
    }

    @Override
    public String name() {
        return "compile-all";
    }

    @Override
    public String description() {
        return "Compile every .grm grammar in a folder and write a report";
    }

    @Override
    public String help() {
        return """
                Compiles every .grm grammar in a folder (and its subfolders) and writes a report of the results.
                Each grammar that compiles is saved as a .cgt|.egt file; a grammar that fails does not stop the others.

                Usage:   %1$s compile-all [options]
                Example: %1$s compile-all
                         %1$s compile-all -d my-grammars -o results.txt --gold

                Options:
                  --help, /?               Displays this help screen
                  -d, --dir <folder>       Folder with the grammars (default: 'test-grammars')
                  -o, --out <filename>     Report file (default: 'grmc-report.txt')
                  -f, --format <name>      Table format: cgt, egt or json (default: 'egt')
                  -c, --out-dir <folder>
                                           Folder for the .cgt|.egt files, keeping the grammars' subfolders
                                           (default: next to each grammar)
                  --conflicts <policy>     How to settle LALR conflicts (default: strict)
                                             strict  every conflict is an error, as in GOLD
                                             shift   shift beats reduce; earlier production wins reduce/reduce
                  -v, --verbose            Verbose, displays progress and timings for each step of each grammar
                  --gold                   Imitate GOLD's output as closely as possible
                  --minimize               Merge lexer DFA states that cannot be told apart

                The exit code is 1 if any grammar failed to compile.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        if (!parsed.positionals().isEmpty()) {
            throw new UsageException("Unexpected argument: " + parsed.positionals().get(0));
        }
        Path dir = Path.of(parsed.value("-d", "--dir").orElse("test-grammars"));
        Path reportFile = Path.of(parsed.value("-o", "--out").orElse("grmc-report.txt"));
        String formatName = parsed.value("-f", "--format").orElse("egt");
        Path outDir = parsed.value("-c", "--out-dir").map(Path::of).orElse(null);
        String policy = parsed.value("--conflicts").orElse("strict");
        ConflictResolutionStrategy strategy = switch (policy) {
            case "strict" -> new StrictConflictStrategy();
            case "shift" -> new ShiftOverReduceStrategy();
            default -> throw new UsageException("Unknown conflict policy '" + policy + "' (use strict or shift)");
        };
        boolean verbose = parsed.flag("-v", "--verbose");
        boolean gold = parsed.flag("--gold");
        boolean minimize = parsed.flag("--minimize");
        SerializationStrategy format = formats.forExtension(formatName.startsWith(".") ? formatName.substring(1)
                : formatName).orElseThrow(() -> new UsageException("Unknown format '" + formatName + "' (use "
                + String.join(", ", formats.supportedExtensions()) + ")"));
        SerializationStrategy writer = gold && format instanceof EgtSerializationStrategy egt
                ? egt.withGoldProperties() : format;
        if (!Files.isDirectory(dir)) {
            err.println("error: not a folder: " + dir);
            return ExitCodes.USAGE;
        }

        List<Path> grammars;
        try (Stream<Path> walk = Files.walk(dir)) {
            grammars = walk.filter(p -> Files.isRegularFile(p)
                            && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".grm"))
                    .sorted().toList();
        }

        StringBuilder report = new StringBuilder();
        report.append("Grammar compilation report\nFolder: ").append(dir).append("\nFormat: ")
                .append(format.fileExtension()).append(gold ? ", gold" : "").append(minimize ? ", minimized" : "").append(", conflicts: ").append(policy)
                .append("\nGrammars: ").append(grammars.size()).append("\n\n");
        int ok = 0;
        int failed = 0;
        long started = System.nanoTime();
        for (Path grm : grammars) {
            Path rel = dir.relativize(grm);
            Path output = outputFor(grm, rel, outDir, format);
            if (verbose) {
                out.println("Compiling " + rel + " ...");
            }
            long t0 = System.nanoTime();
            StringBuilder detail = new StringBuilder();
            String summary = null;
            try {
                summary = compile(grm, output, writer, strategy, gold, minimize, verbose, out, detail);
                ok++;
            } catch (Exception e) {
                failed++;
                if (detail.length() == 0) {
                    detail.append("error: ").append(e.getMessage() != null ? e.getMessage() : e).append('\n');
                }
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            String line = (summary != null ? "OK     " : "FAILED ") + rel + "  (" + ms + " ms)";
            report.append(line).append('\n');
            if (summary != null) {
                report.append("       ").append(summary).append('\n');
            }
            if (detail.length() > 0) {
                report.append(indent(detail.toString())).append('\n');
            }
            out.println(line);
        }
        long totalMs = (System.nanoTime() - started) / 1_000_000;
        String total = "Total: " + grammars.size() + " grammar(s), " + ok + " compiled, " + failed + " failed ("
                + totalMs + " ms)";
        report.append(total).append('\n');
        out.println(total);

        Path parent = reportFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(reportFile, report.toString(), StandardCharsets.UTF_8);
        out.println("Report written to " + reportFile);
        return failed > 0 ? ExitCodes.FAILURE : ExitCodes.OK;
    }

    private static Path outputFor(Path grm, Path rel, Path outDir, SerializationStrategy format) {
        String file = grm.getFileName().toString();
        String base = file.substring(0, file.lastIndexOf('.')) + "." + format.fileExtension();
        if (outDir == null) {
            return grm.resolveSibling(base);
        }
        Path relParent = rel.getParent();
        return (relParent == null ? outDir : outDir.resolve(relParent)).resolve(base);
    }

    private static String indent(String text) {
        StringBuilder sb = new StringBuilder();
        for (String l : text.stripTrailing().split("\n", -1)) {
            sb.append("       ").append(l.stripTrailing()).append('\n');
        }
        return sb.toString();
    }

    /** Compiles one grammar; returns a one-line summary, or throws after filling {@code detail}. */
    private static String compile(Path input, Path output, SerializationStrategy writer,
                                  ConflictResolutionStrategy strategy, boolean gold,
                                  boolean minimize, boolean verbose, PrintStream out, StringBuilder detail)
            throws IOException {
        String source = TextFile.readSource(input);
        List<Diagnostic> warnings = new ArrayList<>();
        DfaTableBuilder dfaBuilder = new SubsetConstructionDfaBuilder(gold);
        if (minimize) {
            dfaBuilder = new MinimizingDfaTableBuilder(dfaBuilder);
        }
        MetaLanguageParser metaParser = new MetaLanguageParser().goldConventions(gold);
        CompiledGrammar grammar;
        try {
            GrammarDefinition definition = metaParser.parse(source);
            warnings.addAll(0, ParseDiagnostics.warnings(metaParser.warnings()));
            grammar = GrammarCompiler.builder()
                    .dfaBuilder(dfaBuilder)
                    .conflictStrategy(strategy)
                    .requireStartSymbol(true)
                    .goldOrder(gold)
                    .lalrBuilder(new LalrOneTableBuilder(gold))
                    .listener(new Listener(out, warnings, verbose))
                    .build()
                    .compile(definition);
        } catch (GrammarSyntaxException e) {
            List<Diagnostic> all = new ArrayList<>(ParseDiagnostics.warnings(metaParser.warnings()));
            all.addAll(ParseDiagnostics.of(e));
            detail.append(render(all, input, source));
            throw new IllegalStateException("syntax errors");
        } catch (GrammarCompilationException e) {
            List<Diagnostic> all = new ArrayList<>(warnings);
            all.addAll(ParseDiagnostics.of(e));
            detail.append(render(all, input, source));
            throw new IllegalStateException("compilation errors");
        }
        if (!warnings.isEmpty()) {
            detail.append(render(warnings, input, source));
        }
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(output, writer.toBytes(grammar));
        return grammar.symbols().size() + " symbols, " + grammar.productions().size() + " productions, "
                + grammar.dfaStates().size() + " DFA states, " + grammar.lalrStates().size()
                + " LALR states -> " + output;
    }

    private static String render(List<Diagnostic> diagnostics, Path input, String source) {
        return new TextDiagnosticRenderer(input.toString(), source).render(diagnostics);
    }

    /** Collects warnings and, when verbose, prints each stage with the time since the previous one. */
    private static final class Listener implements GenerationListener {
        private final PrintStream out;
        private final List<Diagnostic> warnings;
        private final boolean verbose;
        private long last = System.nanoTime();

        Listener(PrintStream out, List<Diagnostic> warnings, boolean verbose) {
            this.out = out;
            this.warnings = warnings;
            this.verbose = verbose;
        }

        @Override
        public void stageCompleted(String stage, String summary) {
            long now = System.nanoTime();
            if (verbose) {
                out.println("  " + stage + ": " + summary + " (" + (now - last) / 1_000_000 + " ms)");
            }
            last = now;
        }

        @Override
        public void warning(String message) {
            warnings.add(Diagnostic.warning(message));
        }

        @Override
        public void warning(String message, Position start, Position end) {
            warnings.add(start == null ? Diagnostic.warning(message) : Diagnostic.warning(message, start, end));
        }

        @Override
        public void conflictResolved(Conflict conflict, Resolution.Choose choice) { }
    }
}
