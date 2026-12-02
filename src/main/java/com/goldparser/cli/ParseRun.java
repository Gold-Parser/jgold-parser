package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.DiagnosticOutput;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.engine.LalrParser;
import com.goldparser.engine.ParseResult;
import com.goldparser.format.TextFile;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.visitor.TreePrinter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/** One pass of {@code parse} over a source file or a folder of them. Loads each language once. */
final class ParseRun {
    private static final String TREE_EXTENSION = ".tree";

    private final ParseOptions options;
    private final LanguageLoader loader;
    private final PrintStream out;
    private final PrintStream err;
    private final Set<Path> languageFiles = new LinkedHashSet<>();

    ParseRun(ParseOptions options, SerializationRegistry formats, PrintStream out, PrintStream err) {
        this.options = options;
        this.loader = new LanguageLoader(formats);
        this.out = out;
        this.err = err;
    }

    /** @return the language files this run used or looked for, which a watcher should observe too */
    Set<Path> languageFiles() {
        return languageFiles;
    }

    /** Parses one file and saves its parse tree next to it as {@code <file>.tree}, or prints it. @return the exit code */
    int parseFile(Path source) throws IOException {
        Optional<Path> languagePath = languageFor(source);
        if (languagePath.isEmpty()) {
            err.println("error: no language found for '" + source + "' (looked in " + options.locator().directory()
                    + "); name one with --lang or --lang-dir");
            return ExitCodes.FAILURE;
        }
        Language language;
        try {
            language = loader.load(languagePath.get());
        } catch (LanguageException e) {
            show(e.diagnostics(), e.file(), e.source());
            return ExitCodes.FAILURE;
        }
        if (!options.json() && !language.warnings().isEmpty()) {
            show(language.warnings(), language.file(), language.source());
        }
        String text = TextFile.readSource(source);
        ParseResult result = parse(language, text);
        List<Diagnostic> diagnostics = ParseDiagnostics.of(result);
        if (options.json()) {
            out.print(DiagnosticOutput.render(diagnostics, source.toString(), text, true));
        } else if (!diagnostics.isEmpty()) {
            err.print(DiagnosticOutput.render(diagnostics, source.toString(), text, false));
        }
        if (result instanceof ParseResult.Accepted accepted) {
            deliverTree(accepted, source);
            return ExitCodes.OK;
        }
        return ExitCodes.FAILURE;
    }

    /** Prints the tree on standard output, or saves it next to the source. */
    private void deliverTree(ParseResult.Accepted accepted, Path source) throws IOException {
        String tree = TreePrinter.print(accepted.root());
        if (options.print()) {
            out.print(tree);
            return;
        }
        Path saved = Path.of(source + TREE_EXTENSION);
        Files.writeString(saved, tree, StandardCharsets.UTF_8);
        if (!options.json()) {
            out.println("Wrote " + saved);
        }
    }

    /** Checks every file of a folder tree, printing PASS or FAIL for each. @return the exit code */
    int checkFolder(Path folder) throws IOException {
        List<Path> sources;
        try (Stream<Path> walk = Files.walk(folder)) {
            sources = walk.filter(Files::isRegularFile).filter(this::selected).sorted().toList();
        }
        Set<Path> brokenLanguages = new HashSet<>();
        int passed = 0;
        int failed = 0;
        int skipped = 0;
        for (Path source : sources) {
            Optional<Path> languagePath = languageFor(source);
            if (languagePath.isEmpty()) {
                skipped++;
                continue;
            }
            String failure = failureOf(source, languagePath.get(), brokenLanguages);
            if (failure == null) {
                passed++;
                out.println("PASS " + source);
            } else {
                failed++;
                out.println("FAIL " + failure);
            }
        }
        out.println(passed + " passed, " + failed + " failed, " + skipped + " skipped");
        return failed == 0 ? ExitCodes.OK : ExitCodes.FAILURE;
    }

    /** @return {@code null} if the file parses, else a one-line reason starting with its name */
    private String failureOf(Path source, Path languagePath, Set<Path> brokenLanguages) throws IOException {
        Language language = null;
        if (!brokenLanguages.contains(languagePath)) {
            try {
                language = loader.load(languagePath);
            } catch (LanguageException e) {
                brokenLanguages.add(languagePath);
                show(e.diagnostics(), e.file(), e.source());
            }
        }
        if (language == null) {
            return source + ": language " + languagePath + " has errors";
        }
        ParseResult result = parse(language, TextFile.readSource(source));
        if (result instanceof ParseResult.Rejected rejected) {
            var error = rejected.error();
            return source + ":" + error.position().line() + ":" + error.position().column() + ": " + error.message();
        }
        return null;
    }

    private ParseResult parse(Language language, String text) {
        AtomicInteger reductions = new AtomicInteger();
        LalrParser parser = new LalrParser(language.grammar()).addSemanticListener(r -> reductions.incrementAndGet());
        long started = System.nanoTime();
        ParseResult result = parser.parse(text);
        if (options.debug()) {
            err.printf("debug: language %s (%s)%n", language.file(), language.grammar());
            err.printf("debug: %d characters, %d reductions, %d error(s), %.1f ms%n", text.length(), reductions.get(),
                    result instanceof ParseResult.Rejected r ? r.errors().size() : 0,
                    (System.nanoTime() - started) / 1e6);
        }
        return result;
    }

    private Optional<Path> languageFor(Path source) {
        Optional<Path> language = options.language().or(() -> options.locator().locate(source));
        language.ifPresent(languageFiles::add);
        return language;
    }

    private boolean selected(Path file) {
        return options.extension().map(e -> LanguageLocator.extensionOf(file).equals(e)).orElse(true);
    }

    private void show(List<Diagnostic> diagnostics, Path file, String source) {
        if (options.json()) {
            out.print(DiagnosticOutput.render(diagnostics, file.toString(), source, true));
        } else {
            err.print(DiagnosticOutput.render(diagnostics, file.toString(), source, false));
        }
    }
}
