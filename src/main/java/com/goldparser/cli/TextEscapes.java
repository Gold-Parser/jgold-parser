package com.goldparser.cli;

/** Backslash escapes for single-line text: reading them from a command line, and showing text on one line. */
final class TextEscapes {
    private TextEscapes() { }

    /** @return {@code text} with {@code \n}, {@code \r}, {@code \t} and {@code \\} replaced by what they stand for */
    static String unescape(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Character replacement = c == '\\' && i + 1 < text.length() ? unescaped(text.charAt(i + 1)) : null;
            if (replacement == null) {
                sb.append(c);
            } else {
                sb.append(replacement.charValue());
                i++;
            }
        }
        return sb.toString();
    }

    /** @return {@code text} on one line: backslash, quote and control characters written as escapes */
    static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                default -> {
                    if (Character.isISOControl(c)) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static Character unescaped(char escape) {
        return switch (escape) {
            case 'n' -> '\n';
            case 'r' -> '\r';
            case 't' -> '\t';
            case '\\' -> '\\';
            default -> null;
        };
    }
}
