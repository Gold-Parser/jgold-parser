package com.goldparser.cli;

import com.goldparser.io.SerializationRegistry;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Decides which language file a source uses (the one named on the command line, else the one found by the
 * source's extension), loads each language once, and remembers every language file it looked for so that a watcher
 * can observe them too.
 */
final class LanguageResolver {
    private final Optional<Path> explicit;
    private final LanguageLocator locator;
    private final LanguageLoader loader;
    private final Set<Path> files = new LinkedHashSet<>();

    /**
     * @param explicit the language file given on the command line, if any
     * @param locator  where to look for the language of a source file when none was given
     * @param formats  the table formats a language may be stored in
     */
    LanguageResolver(Optional<Path> explicit, LanguageLocator locator, SerializationRegistry formats) {
        this.explicit = explicit;
        this.locator = locator;
        this.loader = new LanguageLoader(formats);
    }

    /** @return the language file given on the command line, if any */
    Optional<Path> explicit() {
        explicit.ifPresent(files::add);
        return explicit;
    }

    /**
     * @param source a source file
     * @return its language file: the one given on the command line, else the one found by extension
     */
    Optional<Path> pathFor(Path source) {
        Optional<Path> language = explicit.or(() -> locator.locate(source));
        language.ifPresent(files::add);
        return language;
    }

    /** @return the language in {@code file}; see {@link LanguageLoader#load(Path)} for the failures */
    Language load(Path file) throws LanguageException, IOException {
        return loader.load(file);
    }

    /** @return the language files looked for so far, which a watcher should observe too */
    Set<Path> files() {
        return files;
    }

    /** @return where languages are looked for by extension */
    LanguageLocator locator() {
        return locator;
    }
}
