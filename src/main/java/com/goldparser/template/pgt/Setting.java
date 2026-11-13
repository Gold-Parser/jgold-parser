package com.goldparser.template.pgt;

import java.util.Optional;

/** Directives that configure how the following output is generated. */
enum Setting {
    ID_CASE("ID-CASE"),
    ID_SEPARATOR("ID-SEPARATOR"),
    ID_SYMBOL_PREFIX("ID-SYMBOL-PREFIX"),
    ID_RULE_PREFIX("ID-RULE-PREFIX"),
    DELIMITER("DELIMITER"),
    RANGE_CHARS("RANGE-CHARS"),
    TRUE_VALUE("TRUE-VALUE"),
    FALSE_VALUE("FALSE-VALUE");

    private final String tag;

    Setting(String tag) {
        this.tag = tag;
    }

    String tag() {
        return tag;
    }

    static Optional<Setting> forTag(String tag) {
        for (Setting s : values()) {
            if (s.tag.equals(tag)) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }
}
