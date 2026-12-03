package com.goldparser.template.pgt;

import java.util.Locale;

/**
 * Immutable set of generation options. A {@code ##TAG value} directive produces a modified copy.
 *
 * @param idCase        {@code ##ID-CASE}, default {@link IdCase#AS_IS}
 * @param idSeparator   {@code ##ID-SEPARATOR}, default empty
 * @param symbolPrefix  {@code ##ID-SYMBOL-PREFIX}, default empty
 * @param rulePrefix    {@code ##ID-RULE-PREFIX}, default empty
 * @param idUseRuleBody {@code ##ID-USE-RULE-BODY}: whether rule names include the terminals of the body; anything
 *                      but {@code False} means yes
 * @param delimiter     {@code ##DELIMITER}, default empty
 * @param rangeChars    {@code ##RANGE-CHARS}, default {@code ..}
 * @param trueValue     {@code ##TRUE-VALUE}, default {@code True}
 * @param falseValue    {@code ##FALSE-VALUE}, default {@code False}
 * @param unsetValue    {@code ##UNSET-VALUE}: what a variable without a value (a symbol that is in no group) shows,
 *                      default empty
 */
record RenderSettings(IdCase idCase, String idSeparator, String symbolPrefix, String rulePrefix,
                      boolean idUseRuleBody, String delimiter, String rangeChars, String trueValue,
                      String falseValue, String unsetValue) {

    static RenderSettings defaults() {
        return new RenderSettings(IdCase.AS_IS, "", "", "", true, "", "..", "True", "False", "");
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
                return new RenderSettings(IdCase.parse(value), idSeparator, symbolPrefix, rulePrefix, idUseRuleBody,
                        delimiter, rangeChars, trueValue, falseValue, unsetValue);
            case ID_SEPARATOR:
                return new RenderSettings(idCase, value, symbolPrefix, rulePrefix, idUseRuleBody,
                        delimiter, rangeChars, trueValue, falseValue, unsetValue);
            case ID_SYMBOL_PREFIX:
                return new RenderSettings(idCase, idSeparator, value, rulePrefix, idUseRuleBody,
                        delimiter, rangeChars, trueValue, falseValue, unsetValue);
            case ID_RULE_PREFIX:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, value, idUseRuleBody,
                        delimiter, rangeChars, trueValue, falseValue, unsetValue);
            case ID_USE_RULE_BODY:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix,
                        !value.strip().toUpperCase(Locale.ROOT).equals("FALSE"),
                        delimiter, rangeChars, trueValue, falseValue, unsetValue);
            case DELIMITER:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, idUseRuleBody,
                        value, rangeChars, trueValue, falseValue, unsetValue);
            case RANGE_CHARS:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, idUseRuleBody,
                        delimiter, value, trueValue, falseValue, unsetValue);
            case TRUE_VALUE:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, idUseRuleBody,
                        delimiter, rangeChars, value, falseValue, unsetValue);
            case FALSE_VALUE:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, idUseRuleBody,
                        delimiter, rangeChars, trueValue, value, unsetValue);
            case UNSET_VALUE:
                return new RenderSettings(idCase, idSeparator, symbolPrefix, rulePrefix, idUseRuleBody,
                        delimiter, rangeChars, trueValue, falseValue, value);
            default:
                throw new IllegalStateException("Unhandled setting " + setting);
        }
    }

    /**
     * @param setting an option
     * @return its current value as the text a {@code ##TAG value} directive would give it
     */
    String valueOf(Setting setting) {
        switch (setting) {
            case ID_CASE: return idCase.name();
            case ID_SEPARATOR: return idSeparator;
            case ID_SYMBOL_PREFIX: return symbolPrefix;
            case ID_RULE_PREFIX: return rulePrefix;
            case ID_USE_RULE_BODY: return Boolean.toString(idUseRuleBody);
            case DELIMITER: return delimiter;
            case RANGE_CHARS: return rangeChars;
            case TRUE_VALUE: return trueValue;
            case FALSE_VALUE: return falseValue;
            case UNSET_VALUE: return unsetValue;
            default: throw new IllegalStateException("Unhandled setting " + setting);
        }
    }

    /** @return the configured text for a boolean value */
    String bool(boolean value) {
        return value ? trueValue : falseValue;
    }
}
