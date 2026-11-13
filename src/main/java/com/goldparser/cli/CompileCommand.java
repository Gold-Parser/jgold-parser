package com.goldparser.cli;

import com.goldparser.generator.ConflictResolutionStrategy;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.io.CgtSerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** {@code compile}: GOLD {@code .grm} grammar to {@code .cgt} tables. */
public final class CompileCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--output", "--conflicts");
    private static final Set<String> FLAGS = Set.of("-v", "--verbose");

    @Override
    public String name() {
        return "compile";
    }

    @Override
    public String description() {
        return "Compile a GOLD .grm grammar to a .cgt file";
    }

    @Override
    public String help() {
        return """
                Usage: %s compile <grammar.grm> [options]

                Compiles a GOLD meta-language grammar into DFA and LALR(1) tables and writes them
                as a CGT v1.0 file.

                Options:
                  -o, --output <file>    Output file (default: the grammar name with extension .cgt)
                  --conflicts <policy>   How to settle LALR conflicts (default: strict)
                                           strict  every conflict is an error, as in GOLD
                                           shift   shift beats reduce; earlier production wins reduce/reduce
                  -v, --verbose          Report each compilation stage
                  -h, --help             Show this help

                Exit codes: 0 success, 1 compilation failed, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        Path input = Path.of(parsed.singlePositional("grammar file"));
        Path output = parsed.value("-o", "--output").map(Path::of).orElseGet(() -> defaultOutput(input));
        ConflictResolutionStrategy strategy = strategy(parsed.value("--conflicts").orElse("strict"));
        boolean verbose = parsed.flag("-v", "--verbose");

        CompiledGrammar grammar = GrammarCompiler.builder()
                .conflictStrategy(strategy)
                .listener(new ConsoleListener(out, err, verbose))
                .build()
                .compile(new MetaLanguageParser().parse(input));

        Files.write(output, new CgtSerializationStrategy().toBytes(grammar));
        out.println("Wrote " + output + " (" + grammar.symbols().size() + " symbols, "
                + grammar.productions().size() + " productions, " + grammar.dfaStates().size() + " DFA states, "
                + grammar.lalrStates().size() + " LALR states)");
        return ExitCodes.OK;
    }

    private static ConflictResolutionStrategy strategy(String name) {
        return switch (name) {
            case "strict" -> new StrictConflictStrategy();
            case "shift" -> new ShiftOverReduceStrategy();
            default -> throw new UsageException("Unknown conflict policy '" + name + "' (use strict or shift)");
        };
    }

    private static Path defaultOutput(Path input) {
        String file = input.getFileName().toString();
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        Path parent = input.toAbsolutePath().getParent();
        return parent.resolve(base + ".cgt");
    }

    /** Prints warnings (and, when verbose, stages and resolved conflicts) while compiling. */
    private static final class ConsoleListener implements GenerationListener {
        private final PrintStream out;
        private final PrintStream err;
        private final boolean verbose;

        ConsoleListener(PrintStream out, PrintStream err, boolean verbose) {
            this.out = out;
            this.err = err;
            this.verbose = verbose;
        }

        @Override
        public void stageCompleted(String stage, String summary) {
            if (verbose) {
                out.println(stage + ": " + summary);
            }
        }

        @Override
        public void warning(String message) {
            err.println("warning: " + message);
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
