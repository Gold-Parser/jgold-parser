package com.goldparser.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** Finds the source files of a folder tree, for commands that check a whole folder of test cases. */
final class SourceFiles {
    private SourceFiles() { }

    /**
     * @param option the {@code --ext} value, if given
     * @return it in lower case and without a leading dot
     */
    static Optional<String> normalizeExtension(Optional<String> option) {
        return option.map(e -> e.startsWith(".") ? e.substring(1) : e).map(e -> e.toLowerCase(Locale.ROOT));
    }

    /**
     * @param folder    the folder to search, subfolders included
     * @param extension only files with this normalized extension, if given
     * @return the matching regular files, sorted by path
     */
    static List<Path> in(Path folder, Optional<String> extension) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            return walk.filter(Files::isRegularFile)
                    .filter(file -> extension.map(e -> LanguageLocator.extensionOf(file).equals(e)).orElse(true))
                    .sorted()
                    .toList();
        }
    }
}
