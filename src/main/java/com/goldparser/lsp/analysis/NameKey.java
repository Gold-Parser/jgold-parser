package com.goldparser.lsp.analysis;

import java.util.Locale;

/** The identity of a name: GOLD compares names without regard to case. */
public final class NameKey {
    private static final String LITERAL_PREFIX = "\0";

    private NameKey() { }

    /** @return the key of a name */
    public static String of(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    /** @return the key of an implicit literal terminal, which unlike declared names is case sensitive */
    static String literal(String text) {
        return LITERAL_PREFIX + text;
    }
}
