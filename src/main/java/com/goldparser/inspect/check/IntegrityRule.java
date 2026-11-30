package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;

/** One check of the integrity of a table file. */
public interface IntegrityRule {
    /**
     * @param table    the file
     * @param findings where problems are reported
     */
    void check(InspectedTable table, Findings findings);
}
