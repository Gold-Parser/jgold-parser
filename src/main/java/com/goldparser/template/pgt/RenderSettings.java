package com.goldparser.template.pgt;

/**
 * Immutable set of generation options. A {@code ##TAG value} directive produces a modified copy, which is how
 * scoping works: a block renders with its own copy and the enclosing options are left untouched.
 */
record RenderSettings(IdCase idCase, String idSeparator, String symbolPrefix, String rulePrefix,
                      String delimiter, String rangeChars, String trueValue, String falseValue) {

    static RenderSettings defaults() {
        return new RenderSettings(IdCase.PROPER, "", "", "", "", "..", "True", "False");
    }

    /**
     * @param setting the option to change
     * @param value   its new value
     * @return a copy with the option changed
     * @throws IllegalArgumentException if the value is not valid for the option
     */
    RenderSettings with(Setting setting, String value) {
        switch (setting) {
            case ID_CASE:
                return new RenderSettings(IdCase.parse(value), idSeparator, symbolPrefix, rulePrefix,
                        delimiter, rangeChars, trueValue, falseValue);
            case ID_SEPARATOR:
                return new RenderSettings(idCase, value, symbolPrefix, rulePrefix, delimiter, rangeChars,
                        trueValue, falseValue);
            case ID_SYMBOL_PREFIX:
                return new RenderSettings(idCase, idSeparator, value, rulePrefix, delimiter, rangeChars,
                        trueValue, falseValue);
            case ID_RULE_PREFIX:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, value, delimiter, rangeChars,
                        trueValue, falseValue);
            case DELIMITER:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, value, rangeChars,
                        trueValue, falseValue);
            case RANGE_CHARS:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, delimiter, value,
                        trueValue, falseValue);
            case TRUE_VALUE:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, delimiter, rangeChars,
                        value, falseValue);
            case FALSE_VALUE:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, delimiter, rangeChars,
                        trueValue, value);
            default:
                throw new IllegalStateException("Unhandled setting " + setting);
        }
    }

    /** @return the configured text for a boolean value */
    String bool(boolean value) {
        return value ? trueValue : falseValue;
    }
}
