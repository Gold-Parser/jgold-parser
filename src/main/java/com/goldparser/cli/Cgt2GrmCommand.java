package com.goldparser.cli;

import com.goldparser.decompile.GrammarRebuilder;
import com.goldparser.decompile.GrammarSourceWriter;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * {@code cgt2grm}: rebuilds a GOLD grammar source (.grm) from a compiled grammar table (.cgt or .egt).
 */
public final class Cgt2GrmCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--out");
    private static final Set<String> FLAG_OPTIONS = Set.of("--force", "--no-comments");
    private static final String SCREEN = "-";

    private final SerializationRegistry registry = SerializationRegistry.withDefaults();

    @Override
    public String name() {
        return "cgt2grm";
    }

    @Override
    public String description() {
        return "Rebuild a GOLD grammar (.grm) from a compiled CGT|EGT file";
    }

    @Override
    public String help() {
        return """
                Rebuild a GOLD grammar (.grm) from a compiled CGT|EGT file.

                A CGT keeps the rules and the lexer's automaton but not the grammar's text: the
                terminals' patterns are derived from the automaton, and set names, comments and layout
                are new. Compiling the result gives a language that scans and parses the same way.

                Usage: %1$s cgt2grm [options] <inputfile> [options]

                Examples:
                  %1$s cgt2grm calc.cgt                   writes ./calc.grm
                  %1$s cgt2grm calc.egt -o rebuilt.grm
                  %1$s cgt2grm calc.egt -o -              prints the grammar on screen

                Options:
                  -o, --out <filename>  Output filename (default is '<inputfile w/o path or extension>.grm'
                                        in the current directory; '-' means the screen)
                  --force               Overwrite the output file if it exists (by default it is refused,
                                        so that the original grammar is not replaced by accident)
                  --no-comments         Leave out the explanatory comments
                  -h, --help, /?        Displays this help screen

                Exit code: 0 = done, 1 = done but some terminals could not be rebuilt (see the
                warnings), 2 = usage error, unreadable file or output file exists.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAG_OPTIONS);
        Path input = Path.of(parsed.singlePositional("CGT or EGT file"));
        Optional<String> explicit = parsed.value("-o", "--out");
        boolean toScreen = explicit.filter(SCREEN::equals).isPresent();
        Path target = toScreen ? null : explicit.map(Path::of).orElseGet(() -> Path.of(baseName(input) + ".grm"));
        try {
            if (target != null && Files.exists(target) && !parsed.flag("--force")) {
                return fail(err, target + " exists; use --force to overwrite it");
            }
            CompiledGrammar grammar = load(input);
            GrammarRebuilder.Result rebuilt = new GrammarRebuilder().rebuild(grammar);
            String source = new GrammarSourceWriter(new GrammarSourceWriter.Options(!parsed.flag("--no-comments"),
                    List.of("Rebuilt from " + input.getFileName() + " by cgt2grm.",
                            "The grammar's original text is not stored in a compiled table: the patterns of the",
                            "terminals were derived from the lexer, and names of sets and the layout are new."))).write(
                    rebuilt.definition());
            if (toScreen) {
                out.print(source);
            } else {
                Files.writeString(target, source, StandardCharsets.UTF_8);
            }
            rebuilt.warnings().forEach(w -> err.println("warning: " + w));
            return rebuilt.warnings().isEmpty() ? ExitCodes.OK : ExitCodes.FAILURE;
        } catch (IOException | UncheckedIOException e) {
            return fail(err, e.getMessage());
        }
    }

    private CompiledGrammar load(Path input) throws IOException {
        String extension = extension(input);
        if (!extension.equals("cgt") && !extension.equals("egt")) {
            throw new IOException("Cannot tell the kind of '" + input.getFileName() + "': name it .cgt or .egt");
        }
        if (!Files.isRegularFile(input)) {
            throw new IOException("File not found: " + input);
        }
        try {
            return registry.forExtension(extension).orElseThrow().fromBytes(Files.readAllBytes(input));
        } catch (UncheckedIOException e) {
            throw new IOException(input + ": " + e.getCause().getMessage(), e.getCause());
        }
    }

    private static int fail(PrintStream err, String message) {
        err.println("error: " + message);
        return ExitCodes.USAGE;
    }

    private static String extension(Path file) {
        String n = file.getFileName().toString();
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String baseName(Path file) {
        String n = file.getFileName().toString();
        int dot = n.lastIndexOf('.');
        return dot < 0 ? n : n.substring(0, dot);
    }
}
