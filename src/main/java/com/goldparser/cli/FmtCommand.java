package com.goldparser.cli;

import com.goldparser.format.GrammarFormatter;
import com.goldparser.format.TextFile;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code fmt}: formats GOLD grammar ({@code .grm}) files; only white space changes. */
public final class FmtCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("--eol");
    private static final Set<String> FLAGS = Set.of("-w", "--write", "-c", "--check");
    private static final String STDIN = "-";

    private final InputStream stdin;

    /** Creates the command reading standard input from {@link System#in}. */
    public FmtCommand() {
        this(System.in);
    }

    /** @param stdin where the text comes from when no file is named */
    public FmtCommand(InputStream stdin) {
        this.stdin = stdin;
    }

    @Override
    public String name() {
        return "fmt";
    }

    @Override
    public String description() {
        return "Format GOLD grammar (.grm) files";
    }

    @Override
    public String help() {
        return """
                Formats GOLD grammar (.grm) files. Only white space changes: tokens and comments are kept as they are,
                and a definition the formatter does not understand (for example one with a lexical error) is left alone.

                Usage: %1$s fmt [options] [file...]

                With one file the formatted text is printed to standard output. With no file, or '-', the text is read
                from standard input. Several files need --write or --check.

                Examples:
                  %1$s fmt lang/calc.grm                 print the formatted grammar
                  %1$s fmt --write lang/*.grm            rewrite the files that need it
                  %1$s fmt --check lang/*.grm            list the files that need it; exit code 1 if there are any
                  cat calc.grm | %1$s fmt                format standard input

                Style: the = and ::= of neighbouring definitions line up; continuation lines start with | under the
                operator; one space between the tokens of a rule; comments are kept; at most one blank line in a row;
                one line break at the end of the file; no trailing white space.

                Options:
                  --help, /?            Displays this help screen
                  -w, --write           Rewrite the files in place (only those that change)
                  -c, --check           Don't write anything; list the files that need formatting and exit with 1 if any
                  --eol <lf|crlf>       Use this line break style instead of the file's own
                Files keep their encoding (UTF-8, UTF-16 with a byte-order mark) and a UTF-8 byte-order mark.

                Exit code: 0 = done (with --check: nothing needs formatting), 1 = --check found files that need
                formatting, 2 = usage error or an unreadable file.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        boolean write = parsed.flag("-w", "--write");
        boolean check = parsed.flag("-c", "--check");
        if (write && check) {
            throw new UsageException("--write and --check cannot be used together");
        }
        String eol = switch (parsed.value("--eol").orElse("").toLowerCase(Locale.ROOT)) {
            case "" -> null;
            case "lf" -> "\n";
            case "crlf" -> "\r\n";
            default -> throw new UsageException("Unknown line break style '" + parsed.value("--eol").get()
                    + "' (use lf or crlf)");
        };
        List<String> files = parsed.positionals();
        if (files.isEmpty()) {
            files = List.of(STDIN);
        }
        boolean fromStdin = files.contains(STDIN);
        if (fromStdin && files.size() > 1) {
            throw new UsageException("'-' (standard input) cannot be combined with files");
        }
        if (fromStdin && write) {
            throw new UsageException("--write needs files, not standard input");
        }
        if (files.size() > 1 && !write && !check) {
            throw new UsageException("Several files need --write or --check");
        }

        boolean errors = false;
        boolean needed = false;
        for (String name : files) {
            try {
                byte[] bytes = fromStdin ? stdin.readAllBytes() : Files.readAllBytes(Path.of(name));
                TextFile file = TextFile.decode(bytes);
                String lineBreak = eol != null ? eol : GrammarFormatter.detectEol(file.text());
                String formatted = GrammarFormatter.format(file.text(), lineBreak);
                byte[] result = file.encode(formatted);
                boolean changed = !Arrays.equals(bytes, result);
                if (check) {
                    if (changed) {
                        needed = true;
                        out.println(fromStdin ? "<stdin>" : name);
                    }
                } else if (write) {
                    if (changed) {
                        Files.write(Path.of(name), result);
                    }
                } else {
                    out.write(formatted.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            } catch (IOException | IllegalArgumentException e) {
                err.println("error: " + (fromStdin ? "<stdin>" : name) + ": " + e.getMessage());
                errors = true;
            }
        }
        return errors ? ExitCodes.USAGE : needed ? ExitCodes.FAILURE : ExitCodes.OK;
    }
}
