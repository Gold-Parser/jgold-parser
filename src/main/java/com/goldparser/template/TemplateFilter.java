package com.goldparser.template;

import java.util.Locale;

/**
 * Selects templates by header fields. Language, engine and system version must equal the wanted value (ignoring
 * case); the file name must contain it. A {@code null} criterion matches everything.
 *
 * @param language      wanted language, e.g. {@code C}
 * @param engine        wanted engine name
 * @param systemVersion wanted system version
 * @param fileName      text the file name must contain
 */
public record TemplateFilter(String language, String engine, String systemVersion, String fileName) {

    /** @return a filter that matches every template */
    public static TemplateFilter any() {
        return new TemplateFilter(null, null, null, null);
    }

    /** @return whether the template satisfies every criterion that is set */
    public boolean matches(TemplateSummary t) {
        return equal(language, t.language()) && equal(engine, t.engine()) && equal(systemVersion, t.systemVersion())
                && (fileName == null || lower(t.fileName()).contains(lower(fileName)));
    }

    private static boolean equal(String wanted, String actual) {
        return wanted == null || wanted.strip().equalsIgnoreCase(actual.strip());
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
