package com.goldparser.template.pgt;

import com.goldparser.template.Xml;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The variables visible to a piece of template text, and the substitution of {@code %Variable%} references.
 *
 * <p>Scopes form a chain: a nested loop sees its own variables first, then those of the enclosing blocks.
 * Variable names are matched ignoring case and hyphens, so {@code %CharSetIndex%} and {@code %Char-Set-Index%} are the
 * same variable. A variable can be <em>dynamic</em>, computed from the settings in effect at the moment it is read
 * (the delimiter, for example, so that a {@code ##DELIMITER} line inside a loop applies to that loop). The suffix
 * {@code .XML} escapes any value for XML.
 *
 * <p>Substitution follows GOLD Builder exactly ({@link #substitute}).
 */
final class Scope {
    private final Scope parent;
    private final Map<String, String> values;
    private final Map<String, Supplier<String>> dynamic;
    private final Object subject;

    private Scope(Scope parent, Map<String, String> values, Map<String, Supplier<String>> dynamic, Object subject) {
        this.parent = parent;
        this.values = values;
        this.dynamic = dynamic;
        this.subject = subject;
    }

    /**
     * @param values the global variables, keyed by normalized name
     * @return the outermost scope
     */
    static Scope root(Map<String, String> values) {
        return new Scope(null, values, Map.of(), null);
    }

    /**
     * @param newValues  fixed variables, keyed by normalized name
     * @param newDynamic variables computed when read, keyed by normalized name
     * @param newSubject the grammar object this scope describes (a production, a DFA state, ...)
     * @return a scope nested in this one
     */
    Scope child(Map<String, String> newValues, Map<String, Supplier<String>> newDynamic, Object newSubject) {
        return new Scope(this, newValues, newDynamic, newSubject);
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

    private Optional<String> own(String key) {
        Supplier<String> supplier = dynamic.get(key);
        if (supplier != null) {
            return Optional.of(supplier.get());
        }
        return Optional.ofNullable(values.get(key));
    }

    private Optional<String> lookupNormalized(String key) {
        Optional<String> direct = own(key);
        if (direct.isPresent()) {
            return direct;
        }
        if (key.endsWith(".xml")) {
            Optional<String> base = own(key.substring(0, key.length() - ".xml".length()));
            if (base.isPresent()) {
                return Optional.of(Xml.escape(base.get()));
            }
        }
        return parent == null ? Optional.empty() : parent.lookupNormalized(key);
    }

    /**
     * @param name a variable name as written between the percent signs, not trimmed
     * @return its value, if the variable exists
     */
    Optional<String> lookup(String name) {
        return lookupNormalized(normalize(name));
    }

    /**
     * Expands the variables in a line of template text <em>including its line terminator</em>, exactly as GOLD
     * Builder does:
     * <ul>
     *   <li>a percent sign starts a variable name that runs to the next percent sign, or to the end of the text; so
     *       a percent sign with no partner swallows the rest of the line, terminator included;</li>
     *   <li>a blank name ({@code %%}, {@code % %}, or a percent sign at the very end of a line) stands for one
     *       literal {@code %};</li>
     *   <li>{@code %Col:n%} pads with spaces up to column {@code n}, if the line is not already past it;</li>
     *   <li>any other name is looked up; a name that is not a variable produces nothing.</li>
     * </ul>
     *
     * @param text the template line followed by its line terminator
     * @return the expanded text
     */
    String substitute(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int column = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c != '%') {
                out.append(c);
                column = c == '\r' ? 0 : column + 1;
                i++;
                continue;
            }
            int end = text.indexOf('%', i + 1);
            String name = end < 0 ? text.substring(i + 1) : text.substring(i + 1, end);
            i = end < 0 ? text.length() : end + 1;
            String value = valueOf(name, column);
            out.append(value);
            column += value.length();
        }
        return out.toString();
    }

    private String valueOf(String name, int column) {
        if (name.toUpperCase(Locale.ROOT).startsWith("COL:")) {
            int target = (int) Math.rint(parseNumber(name.substring(4)));
            return target >= column ? " ".repeat(target - column) : "";
        }
        if (name.isBlank()) {
            return "%";
        }
        return lookup(name).orElse("");
    }

    /** Reads the leading number of {@code text}, ignoring what follows it; 0 if there is none (Visual Basic's Val). */
    static double parseNumber(String text) {
        String s = text.strip();
        int end = 0;
        boolean digits = false;
        boolean dot = false;
        if (end < s.length() && (s.charAt(end) == '+' || s.charAt(end) == '-')) {
            end++;
        }
        while (end < s.length()) {
            char c = s.charAt(end);
            if (Character.isDigit(c)) {
                digits = true;
            } else if (c == '.' && !dot) {
                dot = true;
            } else {
                break;
            }
            end++;
        }
        if (!digits) {
            return 0;
        }
        try {
            return Double.parseDouble(s.substring(0, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
