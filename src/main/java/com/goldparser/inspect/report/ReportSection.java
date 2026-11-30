package com.goldparser.inspect.report;

import com.goldparser.inspect.tree.TreeNode;

/** One part of a report. */
public interface ReportSection {
    /** @param root the node the part is added below */
    void appendTo(TreeNode root);
}
