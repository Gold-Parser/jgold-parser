package com.goldparser.generator;

import com.goldparser.engine.Position;
import java.util.List;

/** Thrown when a grammar cannot be compiled (undefined symbols, unresolved conflicts, ...). */
public class GrammarCompilationException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient List<Problem> details;

    /**
     * One problem, with the place in the grammar source it is about when that is known.
     *
     * @param message what is wrong
     * @param start   start of the offending text, or {@code null}
     * @param end     end of the offending text (exclusive), or {@code null}
     * @param labels  further marked spans (start, end, text, primary) to draw with the problem; may be empty
     * @param conflict the table conflict behind this problem, or {@code null}
     */
    public record Problem(String message, Position start, Position end, List<Mark> labels, Conflict conflict) {
        public Problem {
            labels = List.copyOf(labels);
        }

        /** A problem without labels or conflict. */
        public Problem(String message, Position start, Position end) {
            this(message, start, end, List.of(), null);
        }
    }

    /**
     * A marked span of the grammar source.
     *
     * @param start   start of the span
     * @param end     end of the span (exclusive)
     * @param text    short remark
     * @param primary whether it is the main span of the problem
     */
    public record Mark(Position start, Position end, String text, boolean primary) { }

    /** @param details the located problems; at least one */
    public static GrammarCompilationException ofProblems(List<Problem> details) {
        return new GrammarCompilationException(details, true);
    }

    private GrammarCompilationException(List<Problem> details, boolean marker) {
        super(String.join("\n", details.stream().map(Problem::message).toList()));
        this.details = List.copyOf(details);
    }

    /** @param problems one message per problem; at least one */
    public GrammarCompilationException(List<String> problems) {
        this(problems.stream().map(m -> new Problem(m, null, null)).toList(), true);
    }

    /** @param problem a single problem message */
    public GrammarCompilationException(String problem) {
        this(List.of(problem));
    }

    /** @return the individual problem messages */
    public List<String> problems() {
        return details.stream().map(Problem::message).toList();
    }

    /** @return the problems with their source locations */
    public List<Problem> details() {
        return details;
    }
}
