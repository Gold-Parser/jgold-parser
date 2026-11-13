package com.goldparser.generator;

import java.util.List;

/** Thrown when a grammar cannot be compiled (undefined symbols, unresolved conflicts, ...). */
public class GrammarCompilationException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient List<String> problems;

    /** @param problems one message per problem; at least one */
    public GrammarCompilationException(List<String> problems) {
        super(String.join("\n", problems));
        this.problems = List.copyOf(problems);
    }

    /** @param problem a single problem message */
    public GrammarCompilationException(String problem) {
        this(List.of(problem));
    }

    /** @return the individual problem messages */
    public List<String> problems() {
        return problems;
    }
}
