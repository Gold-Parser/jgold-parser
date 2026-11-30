package com.goldparser.inspect.table;

import com.goldparser.model.CharSet;
import com.goldparser.model.Production;

/**
 * Turns the indices stored in a record into text. Implementations differ in how much they look up, so the
 * records and reports that use them do not care whether the user asked for names or for bare indices.
 */
public interface NameResolver {
    /** @return the tables behind the names */
    Tables tables();

    /**
     * @param index a symbol index
     * @return the symbol as text
     */
    String symbol(int index);

    /**
     * @param index a character set index
     * @return the set as text
     */
    String charSet(int index);

    /**
     * @param set a character set
     * @return the set as text
     */
    String charSet(CharSet set);

    /**
     * @param index a rule index
     * @return the rule as text
     */
    String production(int index);

    /**
     * @param rule a rule
     * @return the rule as text
     */
    default String production(Production rule) {
        StringBuilder sb = new StringBuilder(symbol(rule.head())).append(" ::=");
        rule.body().forEach(s -> sb.append(' ').append(symbol(s)));
        return sb.toString();
    }

    /**
     * @param index a group index
     * @return the group as text
     */
    String group(int index);

    /**
     * @param index a state number
     * @return the state as text
     */
    default String state(int index) {
        return "state " + index;
    }

    /**
     * @param tables      the tables to look names up in
     * @param byName      {@code true} for names, {@code false} for bare indices
     * @param formatter   how to write character sets
     * @return a resolver
     */
    static NameResolver of(Tables tables, boolean byName, CharSetFormatter formatter) {
        return byName ? new LookupNames(tables, formatter) : new IndexNames(tables, formatter);
    }
}
