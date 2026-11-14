package com.goldparser.template.pgt;

import com.goldparser.template.Xml;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The variables visible to a piece of template text. Scopes form a chain: a nested loop sees its own variables
 * first, then those of the enclosing blocks. Variable names are matched ignoring case and hyphens, so the older
 * {@code %CharSetIndex%} and the newer {@code %Char-Set-Index%} spellings are the same variable.
 *
 * <p>Two suffixes work on any variable: {@code .XML} escapes the value for XML and {@code .Padded} right-pads it
 * to the longest value of that variable in the same loop.
 */
final class Scope {
    private final Scope parent;
    private final Map<String, String> values;
    private final Map<String, Integer> widths;
    private final Object subject;

    private Scope(Scope parent, Map<String, String> values, Map<String, Integer> widths, Object subject) {
        this.parent = parent;
        this.values = values;
        this.widths = widths;
        this.subject = subject;
    }

    static Scope root() {
        return new Scope(null, Map.of(), Map.of(), null);
    }

    /**
     * @param newValues variables keyed by normalized name
     * @param newWidths longest value length per variable, for {@code .Padded}
     * @param newSubject the grammar object this scope describes (a production, a DFA state, ...)
     * @return a scope nested in this one
     */
    Scope child(Map<String, String> newValues, Map<String, Integer> newWidths, Object newSubject) {
        return new Scope(this, newValues, newWidths, newSubject);
    }

    /** @return the nearest enclosing subject of the given type, or {@code null} */
    <T> T subject(Class<T> type) {
        for (Scope s = this; s != null; s = s.parent) {
            if (type.isInstance(s.subject)) {
                return type.cast(s.subject);
            }
        }
        return null;
    }

    static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT).replace("-", "");
    }

    private Optional<String> lookupNormalized(String key) {
        String direct = values.get(key);
        if (direct != null) {
            return Optional.of(direct);
        }
        if (key.endsWith(".padded")) {
            String base = key.substring(0, key.length() - ".padded".length());
            String value = values.get(base);
            if (value != null) {
                return Optional.of(pad(value, widths.getOrDefault(base, value.length())));
            }
        } else if (key.endsWith(".xml")) {
            String value = values.get(key.substring(0, key.length() - ".xml".length()));
            if (value != null) {
                return Optional.of(Xml.escape(value));
            }
        }
        return parent == null ? Optional.empty() : parent.lookupNormalized(key);
    }

    private static String pad(String value, int width) {
        StringBuilder sb = new StringBuilder(value);
        while (sb.length() < width) {
            sb.append(' ');
        }
        return sb.toString();
    }

    /**
     * Replaces every known {@code %Variable%} in a line. Text that merely looks like a variable, such as
     * {@code printf("%s")}, is left alone.
     *
     * @param line the template line
     * @return the line with variables replaced
     */
    String substitute(String line) {
        StringBuilder out = new StringBuilder(line.length());
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c == '%') {
                int end = line.indexOf('%', i + 1);
                if (end > i + 1 && isVariableName(line, i + 1, end)) {
                    Optional<String> value = lookupNormalized(normalize(line.substring(i + 1, end)));
                    if (value.isPresent()) {
                        out.append(value.get());
                        i = end + 1;
                        continue;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static boolean isVariableName(String s, int from, int to) {
        for (int k = from; k < to; k++) {
            char c = s.charAt(k);
            if (!(Character.isLetterOrDigit(c) || c == '.' || c == '-')) {
                return false;
            }
        }
        return true;
    }
}
