package com.goldparser.lsp.analysis;

import com.goldparser.diagnostic.Diagnostic;
import java.util.List;

/**
 * Everything the server knows about one version of a grammar text. The index and line table are built up front
 * (they are quick); the diagnostics, which compile the grammar, are computed on first use and then kept.
 */
public final class Analysis {
    private final String text;
    private final LineIndex lines;
    private final GrammarIndex index;
    private List<Diagnostic> diagnostics;
    private FirstFollow firstFollow;

    /** @param text the grammar text */
    public Analysis(String text) {
        this.text = text;
        this.lines = new LineIndex(text);
        this.index = GrammarIndex.of(text);
    }

    public String text() {
        return text;
    }

    public LineIndex lines() {
        return lines;
    }

    public GrammarIndex index() {
        return index;
    }

    /** @return the problems of the grammar, from the compiler and the linter */
    public synchronized List<Diagnostic> diagnostics() {
        if (diagnostics == null) {
            diagnostics = GrammarChecker.check(text);
        }
        return diagnostics;
    }

    /** @return nullability, FIRST and FOLLOW of the grammar's nonterminals, computed on first use */
    public synchronized FirstFollow firstFollow() {
        if (firstFollow == null) {
            firstFollow = new FirstFollow(index.rules(), index.startSymbol().orElse(null));
        }
        return firstFollow;
    }
}
