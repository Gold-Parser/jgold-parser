package com.goldparser.cli;

import com.goldparser.io.CgtSerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code dumpcgt}: prints a CGT file as readable text. */
public final class DumpCgtCommand extends GrammarDumpCommand {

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
    protected String fileDescription() {
        return "CGT file";
    }

    @Override
    protected CompiledGrammar read(Path file) throws IOException {
        try {
            return new CgtSerializationStrategy().fromBytes(Files.readAllBytes(file));
        } catch (UncheckedIOException e) {
            throw new IOException(file + ": " + e.getCause().getMessage(), e.getCause());
        }
    }
}
