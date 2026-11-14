package com.goldparser.cli;

import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Shared behaviour of the commands that print a compiled grammar file as text: read the file, dump it, write to
 * standard output or to {@code --output}. A subclass supplies the name, the help text and how to read its format.
 */
abstract class GrammarDumpCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--output");

    private final GrammarDumper dumper = new GrammarDumper();

    /** @return the description of the file argument used in error messages, e.g. {@code "CGT file"} */
    protected abstract String fileDescription();

    /**
     * Reads the grammar file.
     *
     * @param file the file to read
     * @return the grammar
     * @throws IOException if the file is unreadable or not valid for this format
     */
    protected abstract CompiledGrammar read(Path file) throws IOException;

    /**
     * @param file the file being dumped
     * @return extra text printed before the grammar tables, or an empty string
     * @throws IOException if the file is unreadable
     */
    protected String preamble(Path file) throws IOException {
        return "";
    }

    @Override
    public final int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, Set.of());
        Path input = Path.of(parsed.singlePositional(fileDescription()));
        if (!Files.isRegularFile(input)) {
            throw new IOException("File not found: " + input);
        }
        String dump = preamble(input) + dumper.dump(read(input));
        if (parsed.value("-o", "--output").isPresent()) {
            Files.writeString(Path.of(parsed.value("-o", "--output").get()), dump);
        } else {
            out.print(dump);
        }
        return ExitCodes.OK;
    }
}
