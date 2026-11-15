package com.goldparser.template.pgt;

import java.util.Locale;

/**
 * Letter case of generated identifiers ({@code ##ID-CASE}), as GOLD Builder defines it.
 *
 * <p>The case is applied to a whole identifier after spaces have been removed, so there are no word boundaries
 * left to capitalize: {@link #PROPER} turns {@code AddExp} into {@code Addexp} (first letter upper, the rest
 * lower), and {@link #CAMEL} gives {@code addexp}, the same as {@link #LOWER}.
 */
enum IdCase {
    /** Leave the identifier as converted (GOLD's default when {@code ##ID-CASE} is absent or empty). */
    AS_IS,
    /** {@code UPPERCASE}. */
    UPPER,
    /** {@code LOWERCASE}. */
    LOWER,
    /** {@code PROPERCASE} or {@code PASCALCASE}. */
    PROPER,
    /** {@code CAMELCASE}. */
    CAMEL;

    /**
     * Reads the value of {@code ##ID-CASE}: {@code UPPERCASE}, {@code LOWERCASE}, {@code PROPERCASE},
     * {@code PASCALCASE}, {@code CAMELCASE}, {@code ASIS} or {@code NONE}, in any letter case; an empty value means
     * {@link #AS_IS}. (GOLD itself treats any unknown word as "as is"; this reader reports it, to catch typos.)
     *
     * @param text template value
     * @return the matching case
     * @throws IllegalArgumentException if the text names no case
     */
    static IdCase parse(String text) {
        switch (text.strip().toUpperCase(Locale.ROOT)) {
            case "":
            case "ASIS":
            case "NONE":
                return AS_IS;
            case "UPPERCASE":
                return UPPER;
            case "LOWERCASE":
                return LOWER;
            case "PROPERCASE":
            case "PASCALCASE":
                return PROPER;
            case "CAMELCASE":
                return CAMEL;
            default:
                throw new IllegalArgumentException("##ID-CASE must be Uppercase, Lowercase, Propercase, PascalCase, "
                        + "CamelCase or AsIs, not '" + text + "'");
        }
    }

    /**
     * Applies this case to identifier text (GOLD's {@code IdentifierCase}). A space, if the text has any, starts a
     * new word.
     *
     * @param identifier identifier text
     * @return the text in this case
     */
    String apply(String identifier) {
        switch (this) {
            case UPPER:
                return identifier.toUpperCase(Locale.ROOT);
            case LOWER:
                return identifier.toLowerCase(Locale.ROOT);
            case PROPER:
                return capitalizeWords(identifier, true);
            case CAMEL:
                return capitalizeWords(identifier, false);
            default:
                return identifier;
        }
    }

    private static String capitalizeWords(String text, boolean capitalizeFirst) {
        StringBuilder sb = new StringBuilder(text.length());
        boolean upperNext = capitalizeFirst;
        for (char c : text.toCharArray()) {
            if (c == ' ') {
                sb.append(' ');
                upperNext = true;
            } else if (upperNext) {
                sb.append(Character.toUpperCase(c));
                upperNext = false;
            } else {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }
}
