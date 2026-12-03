package com.goldparser.template;

/** Space padding of generated text, as GOLD's {@code .Padded} variables do it. */
public final class Padding {
    private Padding() { }

    /** @return the text with spaces added on the left up to {@code width} characters */
    public static String padLeft(String text, int width) {
        return " ".repeat(Math.max(0, width - text.length())) + text;
    }

    /** @return the text with spaces added on the right up to {@code width} characters */
    public static String padRight(String text, int width) {
        return text + " ".repeat(Math.max(0, width - text.length()));
    }
}
