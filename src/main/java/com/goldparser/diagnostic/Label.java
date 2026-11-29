package com.goldparser.diagnostic;

import com.goldparser.engine.Position;

/**
 * A marked span of the source with an optional short text, shown under the source line when a diagnostic is
 * rendered.
 *
 * @param start   first character of the span
 * @param end     position just after the span; equal to {@code start} for a point between two characters
 * @param text    short remark, or an empty string
 * @param primary {@code true} for the span the diagnostic is about (underlined with {@code ^}); secondary spans
 *                give context (underlined with {@code -})
 */
public record Label(Position start, Position end, String text, boolean primary) {
    public Label {
        if (start == null || end == null) {
            throw new IllegalArgumentException("A label needs a start and an end");
        }
        text = text == null ? "" : text;
    }

    /** @return a primary label */
    public static Label primary(Position start, Position end, String text) {
        return new Label(start, end, text, true);
    }

    /** @return a secondary (context) label */
    public static Label secondary(Position start, Position end, String text) {
        return new Label(start, end, text, false);
    }
}
