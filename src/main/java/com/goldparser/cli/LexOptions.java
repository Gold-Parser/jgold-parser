package com.goldparser.cli;

import com.goldparser.engine.Lexeme;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * What the command line says about how to lex.
 *
 * @param language    the language file, given first or with {@code --lang}; otherwise it is found by {@code locator}
 * @param source      the source file or folder; empty to lex {@code text} or standard input
 * @param text        the text given with {@code --text}, escapes already resolved
 * @param locator     where to look for the language of a source file
 * @param extension   only lex files with this extension (folders only), lower case, without the dot
 * @param significant hide whitespace and comments
 * @param errorsOnly  show only what the lexer could not recognise
 * @param noEof       leave out the end-of-input token
 * @param watch       lex again whenever the source or the language changes
 */
record LexOptions(Optional<Path> language, Optional<Path> source, Optional<String> text, LanguageLocator locator,
                  Optional<String> extension, boolean significant, boolean errorsOnly, boolean noEof,
                  boolean watch) {

    /**
     * @param parsed the parsed command line
     * @return the options in it
     * @throws UsageException if the arguments do not fit together
     */
    static LexOptions from(Arguments parsed) {
        List<String> positionals = parsed.positionals();
        Optional<Path> language = parsed.value("-l", "--lang").map(Path::of);
        Optional<Path> source;
        if (positionals.isEmpty()) {
            if (language.isEmpty()) {
                throw new UsageException("Missing language or source file");
            }
            source = Optional.empty();
        } else if (LanguageLocator.isLanguageFile(Path.of(positionals.get(0)))) {
            if (language.isPresent()) {
                throw new UsageException("The language is given twice: '" + positionals.get(0) + "' and --lang");
            }
            language = Optional.of(Path.of(positionals.get(0)));
            source = positionals.stream().skip(1).findFirst().map(Path::of);
            if (positionals.size() > 2) {
                throw new UsageException("Unexpected argument: " + positionals.get(2));
            }
        } else {
            if (positionals.size() > 1) {
                throw new UsageException("Unexpected argument: " + positionals.get(1)
                        + " (the language, a .grm, .cgt or .egt file, goes first, or after --lang)");
            }
            source = Optional.of(Path.of(positionals.get(0)));
        }
        Optional<String> text = parsed.value("-e", "--text").map(TextEscapes::unescape);
        LexOptions options = new LexOptions(language, source, text, LanguageLocator.forOption(Optional.empty()),
                SourceFiles.normalizeExtension(parsed.value("--ext")), parsed.flag("-s", "--significant"),
                parsed.flag("--errors-only"), parsed.flag("--no-eof"), parsed.flag("-w", "--watch"));
        options.validate();
        return options;
    }

    /** @return whether a lexeme is to be shown */
    boolean shows(Lexeme lexeme) {
        if (errorsOnly) {
            return lexeme.isError();
        }
        return !(noEof && lexeme.isEndOfFile()) && !(significant && !lexeme.significant());
    }

    private void validate() {
        if (source.isPresent() && text.isPresent()) {
            throw new UsageException("--text cannot be combined with a source file");
        }
        if (watch && source.isEmpty() && text.isEmpty()) {
            throw new UsageException("--watch needs a source file, a folder or --text, not standard input");
        }
    }
}
