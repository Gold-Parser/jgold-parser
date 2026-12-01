package com.goldparser.lsp.feature;

import java.util.Collection;
import java.util.stream.Collectors;

/** Small helpers for the markdown of hover texts. */
final class Markdown {
    private static final int MAX_LINES = 14;

    private Markdown() { }

    /** @return a fenced code block, cut after a number of lines */
    static String code(String body) {
        String[] lines = body.split("\n", -1);
        String shown = lines.length <= MAX_LINES ? body
                : String.join("\n", java.util.Arrays.copyOf(lines, MAX_LINES)) + "\n...";
        return "```gold\n" + shown + "\n```";
    }

    /** @return the names as inline code separated by commas, or an em dash when there are none */
    static String codeList(Collection<String> names) {
        return names.isEmpty() ? "—"
                : names.stream().map(n -> "`" + n.replace("`", "'") + "`").collect(Collectors.joining(", "));
    }

    /** @return {@code count} followed by the singular or plural noun */
    static String count(int count, String singular, String plural) {
        return count + " " + (count == 1 ? singular : plural);
    }
}
