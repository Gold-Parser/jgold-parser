package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;

/** No table has two records with the same index. */
public final class DuplicateIndexRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        table.tables().duplicates().forEach((what, extra) ->
                findings.add("Duplicate index", what + " appears " + (extra + 1) + " times"));
    }
}
