package com.goldparser.template;

/** XML text escaping for the {@code .XML} variable suffix. */
public final class Xml {
    private Xml() { }

    /** @return {@code text} with {@code & < > " '} replaced by entities */
    public static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&apos;"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    /** @return like {@link #escape} but writes every character outside 32..126 as a numeric reference */
    public static String escapeAscii(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c >= 32 && c <= 126) {
                sb.append(escape(String.valueOf(c)));
            } else {
                sb.append("&#").append((int) c).append(';');
            }
        }
        return sb.toString();
    }
}
