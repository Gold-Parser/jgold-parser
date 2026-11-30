package com.goldparser.inspect.report;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.tree.TreeNode;

/** The note that reading stopped early, if it did. */
public final class ParseErrorReport implements ReportSection {
    private final InspectedTable table;

    /** @param table the file */
    public ParseErrorReport(InspectedTable table) {
        this.table = table;
    }

    @Override
    public void appendTo(TreeNode root) {
        table.error().ifPresent(e -> root.add("!! parsing stopped: " + e));
    }
}
