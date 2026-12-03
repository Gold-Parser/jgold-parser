package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.DiagnosticOutput;
import com.goldparser.engine.Lexeme;
import com.goldparser.engine.LexemeScanner;
import com.goldparser.format.TextFile;
import com.goldparser.io.SerializationRegistry;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** One pass of {@code lex} over a text, a source file or a folder of them. Loads each language once. */
final class LexRun {
    private final LexOptions options;
    private final LanguageResolver languages;
    private final PrintStream out;
    private final PrintStream err;
    private final Map<Path, Optional<Language>> checked = new HashMap<>();

    LexRun(LexOptions options, SerializationRegistry formats, PrintStream out, PrintStream err) {
        this.options = options;
        this.languages = new LanguageResolver(options.language(), options.locator(), formats);
        this.out = out;
        this.err = err;
    }

    /** @return the language files this run used or looked for, which a watcher should observe too */
    Set<Path> languageFiles() {
        return languages.files();
    }

    /** Lexes a text with the language given on the command line. @return the exit code */
    int lexText(String text) throws IOException {
        Optional<Language> language = languageOf(languages.explicit().orElseThrow());
        return language.isEmpty() ? ExitCodes.FAILURE : print(lex(language.get(), text));
    }

    /** Lexes one file. @return the exit code */
    int lexFile(Path source) throws IOException {
        Optional<Path> languagePath = languages.pathFor(source);
        if (languagePath.isEmpty()) {
            err.println("error: no language found for '" + source + "' (looked in " + languages.locator().directory()
                    + "); name one with --lang");
            return ExitCodes.FAILURE;
        }
        Optional<Language> language = languageOf(languagePath.get());
        return language.isEmpty() ? ExitCodes.FAILURE : print(lex(language.get(), TextFile.readSource(source)));
    }

    /**
     * Lexes every file of a folder tree, each under a header (unless it has nothing to show), then prints the
     * totals. @return the exit code
     */
    int lexFolder(Path folder) throws IOException {
        int lexed = 0;
        int failed = 0;
        int skipped = 0;
        for (Path source : SourceFiles.in(folder, options.extension())) {
            Optional<Path> languagePath = languages.pathFor(source);
            if (languagePath.isEmpty()) {
                skipped++;
                continue;
            }
            Optional<Language> language = languageOf(languagePath.get());
            if (language.isEmpty()) {
                failed++;
                continue;
            }
            Lexed result = lex(language.get(), TextFile.readSource(source));
            if (!result.shown().isEmpty()) {
                out.println("== " + source + " ==");
            }
            print(result);
            if (result.failed()) {
                failed++;
            } else {
                lexed++;
            }
        }
        out.println(lexed + " lexed, " + failed + " with lexical errors, " + skipped + " skipped");
        return failed == 0 ? ExitCodes.OK : ExitCodes.FAILURE;
    }

    /** What lexing a text gave: the lexemes to show, and whether any text could not be tokenized. */
    private record Lexed(List<Lexeme> shown, boolean failed) { }

    private Lexed lex(Language language, String text) {
        List<Lexeme> lexemes = LexemeScanner.scan(language.grammar(), text);
        return new Lexed(lexemes.stream().filter(options::shows).toList(), lexemes.stream().anyMatch(Lexeme::isError));
    }

    private int print(Lexed lexed) {
        out.print(LexemeListing.render(lexed.shown()));
        return lexed.failed() ? ExitCodes.FAILURE : ExitCodes.OK;
    }

    /** @return the loaded language; empty, after reporting its problems once, if it has errors */
    private Optional<Language> languageOf(Path file) throws IOException {
        Optional<Language> cached = checked.get(file);
        if (cached == null) {
            cached = load(file);
            checked.put(file, cached);
        }
        return cached;
    }

    private Optional<Language> load(Path file) throws IOException {
        try {
            Language language = languages.load(file);
            show(language.warnings(), language.file(), language.source());
            return Optional.of(language);
        } catch (LanguageException e) {
            show(e.diagnostics(), e.file(), e.source());
            return Optional.empty();
        }
    }

    private void show(List<Diagnostic> diagnostics, Path file, String source) {
        if (!diagnostics.isEmpty()) {
            err.print(DiagnosticOutput.render(diagnostics, file.toString(), source, false));
        }
    }
}
