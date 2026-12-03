package com.goldparser.template.pgt;

import java.util.Locale;
import java.util.Optional;

/** Directives that configure how the following output is generated (GOLD's "global variables"). */
enum Setting {
    ID_CASE("ID-CASE"),
    ID_SEPARATOR("ID-SEPARATOR"),
    ID_SYMBOL_PREFIX("ID-SYMBOL-PREFIX"),
    ID_RULE_PREFIX("ID-RULE-PREFIX"),
    ID_USE_RULE_BODY("ID-USE-RULE-BODY"),
    DELIMITER("DELIMITER"),
    RANGE_CHARS("RANGE-CHARS"),
    TRUE_VALUE("TRUE-VALUE"),
    FALSE_VALUE("FALSE-VALUE"),
    UNSET_VALUE("UNSET-VALUE");

    private final String tag;
    private final String variable;

    Setting(String tag) {
        this.tag = tag;
        this.variable = camelCase(tag);
    }

    String tag() {
        return tag;
    }

    /** @return the tag as a camel case variable name, e.g. {@code idSymbolPrefix} for {@code ID-SYMBOL-PREFIX} */
    String variable() {
        return variable;
    }

    private static String camelCase(String tag) {
        StringBuilder name = new StringBuilder();
        for (String word : tag.toLowerCase(Locale.ROOT).split("-")) {
            name.append(name.length() == 0 ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return name.toString();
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
