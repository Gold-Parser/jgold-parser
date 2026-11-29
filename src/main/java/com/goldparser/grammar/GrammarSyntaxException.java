package com.goldparser.grammar;

import com.goldparser.engine.Position;
import java.util.List;

/**
 * Thrown when GOLD meta-language source cannot be parsed or a definition is inconsistent. The meta-language parser
 * recovers at the next definition, so one exception can carry every problem found in the file.
 */
public class GrammarSyntaxException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient List<Problem> problems;

    /**
     * One problem in the grammar source.
     *
     * @param message what is wrong
     * @param start   first offending character, or {@code null} if the location is unknown
     * @param end     position just after the offending text; {@code null} exactly when {@code start} is
     * @param expected the tokens that would have been valid instead of the offending one (e.g. {@code =}); empty if
     *                 the problem is not a "missing token" problem
     * @param insertAt where a missing token would go (the end of the previous token) when the offending token is on a
     *                 later line, otherwise {@code null}
     */
    public record Problem(String message, Position start, Position end, List<String> expected, Position insertAt) {
        /** A problem that is not about a missing token. */
        public Problem(String message, Position start, Position end) {
            this(message, start, end, List.of(), null);
        }

        public Problem {
            expected = List.copyOf(expected);
        }

        /** @return the one-based line, or 0 if unknown */
        public int line() {
            return start == null ? 0 : start.line();
        }
    }

    /**
     * @param message problem description
     * @param start   start of the offending text
     * @param end     end of the offending text (exclusive)
     */
    public GrammarSyntaxException(String message, Position start, Position end) {
        this(List.of(new Problem(message, start, end)));
    }

    /** @param problems every problem found; at least one, in source order */
    public GrammarSyntaxException(List<Problem> problems) {
        super(describe(problems));
        this.problems = List.copyOf(problems);
    }

    private static String describe(List<Problem> problems) {
        Problem first = problems.get(0);
        String text = first.line() > 0 ? "line " + first.line() + ": " + first.message() : first.message();
        return problems.size() == 1 ? text : text + " (and " + (problems.size() - 1) + " more)";
    }

    /** @return the one-based line of the first problem, or 0 if unknown */
    public int line() {
        return problems.get(0).line();
    }

    /** @return every problem, in source order */
    public List<Problem> problems() {
        return problems;
    }
}
