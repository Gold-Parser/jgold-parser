package com.goldparser.cli;

import com.goldparser.io.CgtSerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** {@code dumpcgt}: prints a CGT file as readable text. */
public final class DumpCgtCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--output");

    @Override
    public String name() {
        return "dumpcgt";
    }

    @Override
    public String description() {
        return "Dump a CGT file to human-readable text";
    }

    @Override
    public String help() {
        return """
                Usage: %s dumpcgt <file.cgt> [options]

                Prints the properties, symbols, character sets, productions, DFA states and LALR
                states of a compiled grammar table.

                Options:
                  -o, --output <file>    Write the dump to a file instead of standard output
                  -h, --help             Show this help

                Exit codes: 0 success, 1 unreadable or invalid file, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, Set.of());
        Path input = Path.of(parsed.singlePositional("CGT file"));
        CompiledGrammar grammar;
        try {
            grammar = new CgtSerializationStrategy().fromBytes(Files.readAllBytes(input));
        } catch (java.io.UncheckedIOException e) {
            throw new IOException(input + ": " + e.getCause().getMessage(), e.getCause());
        }
        String dump = new GrammarDumper().dump(grammar);
        if (parsed.value("-o", "--output").isPresent()) {
            Files.writeString(Path.of(parsed.value("-o", "--output").get()), dump);
        } else {
            out.print(dump);
        }
        return ExitCodes.OK;
    }
}
