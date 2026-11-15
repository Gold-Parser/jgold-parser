package com.goldparser.template.pebble;

import com.goldparser.template.NameWords;
import java.util.List;
import java.util.Locale;

/**
 * The naming conventions offered as Pebble filters, as plain functions so they can be used and tested without a
 * template engine. Words come from {@link NameWords#split(String)}; {@code null} stays {@code null}.
 *
 * <table>
 *   <caption>Results for {@code "Add Exp"}</caption>
 *   <tr><td>properCase</td><td>Add Exp</td></tr>
 *   <tr><td>pascalCase</td><td>AddExp</td></tr>
 *   <tr><td>camelCase</td><td>addExp</td></tr>
 *   <tr><td>kebabCase / kebabUpperCase</td><td>add-exp / ADD-EXP</td></tr>
 *   <tr><td>snakeCase / snakeUpperCase</td><td>add_exp / ADD_EXP</td></tr>
 *   <tr><td>uppercase / lowercase</td><td>ADD EXP / add exp (the text itself, not split into words)</td></tr>
 * </table>
 */
public final class CaseConversions {
    private CaseConversions() { }

    private enum Style { LOWER, UPPER, CAPITALIZED }

    /** @return the text in upper case, otherwise unchanged */
    public static String uppercase(String text) {
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }

    /** @return the text in lower case, otherwise unchanged */
    public static String lowercase(String text) {
        return text == null ? null : text.toLowerCase(Locale.ROOT);
    }

    /**
     * The case GOLD calls Propercase when it is applied to a finished identifier: first letter upper, the rest lower,
     * with no word splitting ({@code AddExp} gives {@code Addexp}).
     *
     * @return the text with its first letter in upper case and all others in lower case
     */
    public static String capitalized(String text) {
        return text == null || text.isEmpty() ? text : apply(text, Style.CAPITALIZED);
    }

    /** @return the words capitalized and separated by single spaces */
    public static String properCase(String text) {
        return join(text, " ", Style.CAPITALIZED, Style.CAPITALIZED);
    }

    /** @return the words capitalized and joined, e.g. {@code AddExp} */
    public static String pascalCase(String text) {
        return join(text, "", Style.CAPITALIZED, Style.CAPITALIZED);
    }

    /** @return like {@link #pascalCase} but starting with a lower-case letter, e.g. {@code addExp} */
    public static String camelCase(String text) {
        return join(text, "", Style.LOWER, Style.CAPITALIZED);
    }

    /** @return lower-case words joined by hyphens, e.g. {@code add-exp} */
    public static String kebabCase(String text) {
        return join(text, "-", Style.LOWER, Style.LOWER);
    }

    /** @return upper-case words joined by hyphens, e.g. {@code ADD-EXP} */
    public static String kebabUpperCase(String text) {
        return join(text, "-", Style.UPPER, Style.UPPER);
    }

    /** @return lower-case words joined by underscores, e.g. {@code add_exp} */
    public static String snakeCase(String text) {
        return join(text, "_", Style.LOWER, Style.LOWER);
    }

    /** @return upper-case words joined by underscores, e.g. {@code ADD_EXP} */
    public static String snakeUpperCase(String text) {
        return join(text, "_", Style.UPPER, Style.UPPER);
    }

    private static String join(String text, String separator, Style first, Style rest) {
        if (text == null) {
            return null;
        }
        List<String> words = NameWords.split(text);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size(); i++) {
            if (i > 0) {
                sb.append(separator);
            }
            sb.append(apply(words.get(i), i == 0 ? first : rest));
        }
        return sb.toString();
    }

    private static String apply(String word, Style style) {
        switch (style) {
            case LOWER:
                return word.toLowerCase(Locale.ROOT);
            case UPPER:
                return word.toUpperCase(Locale.ROOT);
            default:
                int first = word.offsetByCodePoints(0, 1);
                return word.substring(0, first).toUpperCase(Locale.ROOT)
                        + word.substring(first).toLowerCase(Locale.ROOT);
        }
    }
}
