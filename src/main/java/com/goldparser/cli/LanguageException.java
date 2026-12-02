package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import java.nio.file.Path;
import java.util.List;

/** A language file that cannot be used, with the problems found in it. */
final class LanguageException extends Exception {
    private static final long serialVersionUID = 1L;

    private final transient Path file;
    private final transient String source;
    private final transient List<Diagnostic> diagnostics;

    /**
     * @param file        the language file
     * @param source      its text, which the diagnostics' positions refer to; empty for a table file
     * @param diagnostics the problems, at least one
     */
    LanguageException(Path file, String source, List<Diagnostic> diagnostics) {
        super(diagnostics.isEmpty() ? file.toString() : diagnostics.get(0).message());
        this.file = file;
        this.source = source;
        this.diagnostics = List.copyOf(diagnostics);
    }

    Path file() {
        return file;
    }

    String source() {
        return source;
    }

    List<Diagnostic> diagnostics() {
        return diagnostics;
    }
}
