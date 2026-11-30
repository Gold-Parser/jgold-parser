package com.goldparser.inspect.report;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.check.Findings;
import com.goldparser.inspect.check.IntegrityChecker;
import com.goldparser.inspect.tree.TreeNode;

/** The result of the integrity check. */
public final class IntegrityReport implements ReportSection {
    private static final int LIMIT_PER_KIND = 25;

    private final InspectedTable table;
    private final IntegrityChecker checker;
    private final boolean listAll;

    /**
     * @param table   the file
     * @param checker the checks to run
     * @param listAll list every finding instead of {@value #LIMIT_PER_KIND} per kind
     */
    public IntegrityReport(InspectedTable table, IntegrityChecker checker, boolean listAll) {
        this.table = table;
        this.checker = checker;
        this.listAll = listAll;
    }

    @Override
    public void appendTo(TreeNode root) {
        TreeNode n = root.add("Integrity check");
        Findings findings = checker.check(table);
        if (findings.isEmpty()) {
            n.add("no problems found");
        } else {
            findings.appendTo(n, listAll ? Integer.MAX_VALUE : LIMIT_PER_KIND);
        }
    }
}
