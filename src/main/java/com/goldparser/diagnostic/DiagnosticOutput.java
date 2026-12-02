package com.goldparser.diagnostic;

import java.util.List;

/** Picks between the two ways to present diagnostics: underlined source text, or one line of JSON. */
public final class DiagnosticOutput {
    private DiagnosticOutput() { }

    /**
     * @param diagnostics what to show
     * @param sourceName  the file name shown with them
     * @param source      the text their positions refer to
     * @param json        {@code true} for one line of JSON, {@code false} for rustc-style text
     * @return the presentation, ending with a line break; empty for text with no diagnostics
     */
    public static String render(List<Diagnostic> diagnostics, String sourceName, CharSequence source, boolean json) {
        if (json) {
            return new JsonDiagnosticRenderer(sourceName).render(diagnostics) + "\n";
        }
        return new TextDiagnosticRenderer(sourceName, source).render(diagnostics);
    }
}
