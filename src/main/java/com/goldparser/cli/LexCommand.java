package com.goldparser.cli;

import com.goldparser.format.TextFile;
import com.goldparser.io.SerializationRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** {@code lex}: lists the tokens of a source text, with their positions, without parsing it. */
public final class LexCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-l", "--lang", "-e", "--text", "--ext");
    private static final Set<String> FLAGS = Set.of("-s", "--significant", "--errors-only", "--no-eof", "-w",
            "--watch");

    private final SerializationRegistry formats;
    private final InputStream stdin;

    /** Creates the command with the built-in table formats, reading standard input. */
    public LexCommand() {
        this(SerializationRegistry.withDefaults(), System.in);
    }

    /**
     * @param formats the table formats the language may be stored in
     * @param stdin   where the text comes from when no file or {@code --text} is given
     */
    public LexCommand(SerializationRegistry formats, InputStream stdin) {
        this.formats = formats;
        this.stdin = stdin;
    }

    @Override
    public String name() {
        return "lex";
    }

    @Override
    public String description() {
        return "List the tokens of a source text with their positions, without parsing (debug terminals)";
    }

    @Override
    public String help() {
        return """
                Lists the tokens of a source text with their positions and the accepting terminal,
                without parsing. Use it to debug terminal patterns.

                Usage: %1$s lex <language> [source-file] [options]
                       %1$s lex <source-file> --lang <language> [options]

                <language> is a grammar (.grm, compiled on the fly) or a compiled  (.cgt|.egt). A first
                argument ending in .grm or .cgt|.egt is the language; otherwise it is the source file and the
                language comes from --lang, or is inferred from the source's extension.
                The source is read from the file, from --text, or from standard input if neither is given.

                Examples:
                  %1$s lex lang/calc.grm lang/valid_sample1.calc
                  %1$s lex lang/calc.grm --text "1 + (2 * x)"
                  echo "1 + 2" | %1$s lex lang/calc.cgt --significant

                Output, one token per line:
                  line:col-line:col  [start,end)  Symbol  "text"
                Positions are 1-based and the end is exclusive; offsets are 0-based UTF-16 indices.
                Symbols that are not plain terminals show their kind, e.g. 'Whitespace (Whitespace)' or
                'Error (Error)'; tokens inside a comment are tagged 'in line comment' / 'in block comment'.
                The exit code is 1 if the text contains anything the lexer could not tokenize.

                Options:
                  --help, /?            Displays this help screen
                  -l, --lang <file>     .cgt|.egt or grammar (.grm) file of the language
                  -e, --text <string>   Lex this text instead of a file (\\n, \\r, \\t and \\\\ are unescaped)
                  -s, --significant     Hide whitespace and comments (what the parser would see)
                  --errors-only         Print only the tokens the lexer could not recognise
                  --no-eof              Don't print the final EOF token
                  -w, --watch           Lex again whenever the source or the language file changes, until Ctrl+C
                  --ext <ext>           With a folder: only lex files with this extension

                A folder instead of a source file lexes every file in it (and its subfolders), each under
                a '== file ==' header, then prints the totals; the exit code is 1 if any file has lexical
                errors. Files with no language are skipped. With --watch, new and changed files are picked
                up too, and --watch with --text re-lexes the text each time the grammar is saved.
                """.formatted(CommandLineRunner.PROGRAM);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        LexOptions options = LexOptions.from(Arguments.parse(args, VALUE_OPTIONS, FLAGS));
        boolean folder = options.source().filter(Files::isDirectory).isPresent();
        if (options.source().filter(Files::exists).isEmpty() && options.source().isPresent()) {
            err.println("error: cannot read " + options.source().get());
            return ExitCodes.FAILURE;
        }
        if (!folder && options.extension().isPresent()) {
            throw new UsageException("--ext is for folders");
        }
        WatchLoop.Pass pass = () -> lexOnce(options, folder, out, err);
        if (!options.watch()) {
            return pass.run().code();
        }
        String watching = options.source().map(Path::toString).orElse("the text");
        return new WatchLoop().run(pass, () -> out.println("Watching " + watching + " (Ctrl+C to stop)"));
    }

    private WatchLoop.Result lexOnce(LexOptions options, boolean folder, PrintStream out, PrintStream err)
            throws IOException {
        LexRun run = new LexRun(options, formats, out, err);
        int code;
        if (options.source().isEmpty()) {
            code = run.lexText(options.text().isPresent() ? options.text().get() : readStandardInput());
        } else {
            code = folder ? run.lexFolder(options.source().get()) : run.lexFile(options.source().get());
        }
        List<Path> watched = new ArrayList<>(run.languageFiles());
        options.source().ifPresent(watched::add);
        if (folder && options.language().isEmpty()) {
            watched.add(options.locator().directory());
        }
        return new WatchLoop.Result(code, watched);
    }

    private String readStandardInput() throws IOException {
        return TextFile.decodeSource(stdin.readAllBytes());
    }
}
