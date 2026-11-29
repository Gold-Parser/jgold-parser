package com.goldparser.diagnostic;

import com.goldparser.engine.Position;
import java.util.List;

/**
 * One problem found in a source text, in a form that tools can both show to people and consume: where it is, what
 * the parser would have accepted instead, and a message.
 *
 * @param severity error or warning
 * @param message  the full human-readable message (without the position)
 * @param position where the problem starts (inclusive), or {@code null} if it has no location in the text
 * @param end      where it ends (exclusive); {@code null} exactly when {@code position} is
 * @param expected what would have been accepted here, e.g. {@code '('}, {@code Number}; empty if not applicable
 * @param labels   marked spans for rendering; when empty, the renderer underlines {@code position..end}
 * @param code     short identifier of the kind of finding, e.g. {@code unused-terminal}; {@code null} if it has none
 */
public record Diagnostic(Severity severity, String message, Position position, Position end, List<String> expected,
                         List<Label> labels, String code) {
    public Diagnostic {
        if (severity == null || message == null) {
            throw new IllegalArgumentException("A diagnostic needs a severity and a message");
        }
        if ((position == null) != (end == null)) {
            throw new IllegalArgumentException("position and end must both be set or both be null");
        }
        expected = List.copyOf(expected);
        labels = List.copyOf(labels);
    }

    /** A diagnostic without a code. */
    public Diagnostic(Severity severity, String message, Position position, Position end, List<String> expected,
                      List<Label> labels) {
        this(severity, message, position, end, expected, labels, null);
    }

    /**
     * @param message  the message
     * @param position start of the problem
     * @param end      end of the problem (exclusive)
     * @param expected acceptable alternatives, possibly empty
     * @return an error diagnostic without labels
     */
    public static Diagnostic error(String message, Position position, Position end, List<String> expected) {
        return new Diagnostic(Severity.ERROR, message, position, end, expected, List.of());
    }

    /** @return a warning about the span {@code position..end} */
    public static Diagnostic warning(String message, Position position, Position end) {
        return new Diagnostic(Severity.WARNING, message, position, end, List.of(), List.of());
    }

    /** @return an error that has no location in the source text */
    public static Diagnostic error(String message) {
        return new Diagnostic(Severity.ERROR, message, null, null, List.of(), List.of());
    }

    /** @return a warning that has no location in the source text */
    public static Diagnostic warning(String message) {
        return new Diagnostic(Severity.WARNING, message, null, null, List.of(), List.of());
    }

    /** @return a copy with these labels */
    public Diagnostic withLabels(List<Label> newLabels) {
        return new Diagnostic(severity, message, position, end, expected, newLabels, code);
    }

    /** @return a copy with this code */
    public Diagnostic withCode(String newCode) {
        return new Diagnostic(severity, message, position, end, expected, labels, newCode);
    }

    /** @return {@code true} if {@link #position()} is known */
    public boolean hasLocation() {
        return position != null;
    }

    /** @return the labels to render: the given ones, or one primary label over the whole span */
    public List<Label> effectiveLabels() {
        if (!labels.isEmpty() || !hasLocation()) {
            return labels;
        }
        return List.of(Label.primary(position, end, ""));
    }
}
