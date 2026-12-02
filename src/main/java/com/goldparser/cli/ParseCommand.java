package com.goldparser.cli;

import com.goldparser.io.SerializationRegistry;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** {@code parse}: parses a source file, or checks a folder of them, with a language given as tables or grammar. */
public final class ParseCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-l", "--lang", "--lang-dir", "--ext");
    private static final Set<String> FLAGS = Set.of("--debug", "--json-diagnostics", "-w", "--watch", "-p", "--print");

    private final SerializationRegistry formats;

    /** Creates the command with the built-in table formats. */
    public ParseCommand() {
        this(SerializationRegistry.withDefaults());
    }

    /** @param formats the table formats the language may be stored in */
    public ParseCommand(SerializationRegistry formats) {
        this.formats = formats;
    }

    @Override
    public String name() {
        return "parse";
    }

    @Override
    public String description() {
        return "Parse a source file (or check a folder of them) with a .cgt|.egt|.grm language";
    }

    @Override
    public String help() {
        return """
                Parses a source file according to a cgt file and saves the result.

                Usage: %1$s parse [options] source-file-or-folder [options]

                Examples:
                    %1$s parse lang/valid_sample2.calc
                    %1$s parse lang/valid_sample2.calc --lang=lang/calc.cgt

                If --lang is not specified, the language directory (--lang-dir, the jgold.lang.dir
                system property, or ./lang) is searched for a CGT|EGT file named after the source file's extension
                (or, failing that, a grammar named after it).

                The language may also be a grammar: --lang=lang/calc.grm compiles it on the fly, and any
                problems in the grammar are reported with the diagnostic options below.

                The parse tree is saved next to the source file as <source-file>.tree, unless --print is given.

                --help, /?         Displays this help screen
                -l, --lang <file>  CGT|EGT or grammar (.grm) file of language (default: "{lang-dir}/{src ext}.cgt|.egt")
                --lang-dir <dir>   Directory to look for language files in
                -p, --print        Print the parse tree on the screen instead of saving it to a file
                --debug            Display debug information

                Errors: all syntax errors found in the file are reported, not only the first. By default
                each is shown with its source line underlined on stderr, followed by the error count.

                --json-diagnostics  Print the errors as one JSON document on stdout (for editors and
                                    language servers) instead of text on stderr. Nothing else is printed
                                    on stdout in this mode.

                Live mode and test-case folders:
                -w, --watch         Parse again whenever the source or the language file changes, until Ctrl+C
                A folder instead of a source file checks every file in it (and its subfolders): one PASS /
                FAIL line each, then the totals; the exit code is 1 if any failed. Nothing is saved, and
                files with no language (see above) are skipped. With --watch, new and changed files are
                picked up too.
                --ext <ext>         Only check files with this extension (folders only)

                Exit codes: 0 success, 1 parsing failed, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        ParseOptions options = ParseOptions.from(parsed);
        Path target = Path.of(parsed.singlePositional("source file or folder"));
        boolean folder = Files.isDirectory(target);
        if (!Files.exists(target)) {
            err.println("error: cannot read " + target);
            return ExitCodes.FAILURE;
        }
        if (folder && options.json()) {
            throw new UsageException("--json-diagnostics needs a source file, not a folder");
        }
        if (options.print() && options.json()) {
            throw new UsageException("--print cannot be combined with --json-diagnostics");
        }
        if (!folder && options.extension().isPresent()) {
            throw new UsageException("--ext is for folders");
        }
        if (!parsed.flag("-w", "--watch")) {
            return runOnce(options, target, folder, out, err).code();
        }
        return watch(options, target, folder, out, err);
    }

    private Outcome runOnce(ParseOptions options, Path target, boolean folder, PrintStream out, PrintStream err)
            throws IOException {
        ParseRun run = new ParseRun(options, formats, out, err);
        int code = folder ? run.checkFolder(target) : run.parseFile(target);
        return new Outcome(code, run.languageFiles());
    }

    /** Runs, waits for a change of the source or its languages, and runs again, until the process is stopped. */
    private int watch(ParseOptions options, Path target, boolean folder, PrintStream out, PrintStream err)
            throws IOException {
        ChangeWatcher watcher = new ChangeWatcher();
        int code = ExitCodes.OK;
        try {
            while (true) {
                Outcome outcome = runOnce(options, target, folder, out, err);
                code = outcome.code();
                if (!options.json()) {
                    out.println("Watching " + target + " (Ctrl+C to stop)");
                }
                List<Path> watched = new ArrayList<>(List.of(target));
                watched.addAll(outcome.languageFiles());
                if (folder) {
                    watched.add(options.locator().directory());
                }
                watcher.awaitChange(watched);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return code;
        }
    }

    private record Outcome(int code, Set<Path> languageFiles) { }
}
