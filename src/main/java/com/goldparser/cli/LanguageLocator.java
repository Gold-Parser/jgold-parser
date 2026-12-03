package com.goldparser.cli;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Finds the language of a source file by its extension: {@code <dir>/<ext>.cgt}, then {@code .egt}, then a
 * grammar {@code <dir>/<ext>.grm}.
 */
final class LanguageLocator {
    /** System property naming the language directory. */
    static final String DIR_PROPERTY = "jgold.lang.dir";
    private static final String DEFAULT_DIR = "lang";
    private static final List<String> LANGUAGE_EXTENSIONS = List.of("cgt", "egt", "grm");

    private final Path directory;

    /** @param directory where language files are looked for */
    LanguageLocator(Path directory) {
        this.directory = directory;
    }

    /**
     * @param option the {@code --lang-dir} value, if given
     * @return a locator for that directory, else the one in the {@value #DIR_PROPERTY} property, else {@code ./lang}
     */
    static LanguageLocator forOption(Optional<String> option) {
        return new LanguageLocator(Path.of(option.orElseGet(() -> System.getProperty(DIR_PROPERTY, DEFAULT_DIR))));
    }

    /** @return the directory searched */
    Path directory() {
        return directory;
    }

    /**
     * @param source a source file
     * @return its language file, if the directory has one for the source's extension
     */
    Optional<Path> locate(Path source) {
        String extension = extensionOf(source);
        if (extension.isEmpty()) {
            return Optional.empty();
        }
        return LANGUAGE_EXTENSIONS.stream()
                .map(languageExtension -> directory.resolve(extension + "." + languageExtension))
                .filter(Files::isRegularFile)
                .findFirst();
    }

    /** @return whether the file name says it is a language: a table file or a grammar */
    static boolean isLanguageFile(Path file) {
        return LANGUAGE_EXTENSIONS.contains(extensionOf(file));
    }

    /** @return the lower-case extension of the file name without the dot, or an empty string */
    static String extensionOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
