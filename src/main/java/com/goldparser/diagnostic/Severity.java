package com.goldparser.diagnostic;

import java.util.Locale;

/** How serious a {@link Diagnostic} is. */
public enum Severity {
    /** The input is rejected. */
    ERROR,
    /** The input is accepted but something deserves attention. */
    WARNING;

    /** @return the lower-case word used in rendered output, e.g. {@code error} */
    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
