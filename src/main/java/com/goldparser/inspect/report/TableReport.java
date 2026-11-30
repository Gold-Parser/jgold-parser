package com.goldparser.inspect.report;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.check.IntegrityChecker;
import com.goldparser.inspect.select.Selection;
import com.goldparser.inspect.table.CharSetFormatter;
import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.tree.TreeNode;
import java.util.ArrayList;
import java.util.List;

/** The report of one file: summary, records, flags, integrity check and the note about early stops. */
public final class TableReport implements ReportSection {
    private final List<ReportSection> sections = new ArrayList<>();

    /**
     * @param table     the file
     * @param selection what to show
     * @param options   the layout
     */
    public TableReport(InspectedTable table, Selection selection, ReportOptions options) {
        CharSetFormatter sets = options.fullSets() ? CharSetFormatter.full() : CharSetFormatter.shortened();
        NameResolver names = NameResolver.of(table.tables(), options.byName(), sets);
        if (selection.showsSummary()) {
            sections.add(new SummaryReport(table));
        }
        sections.add(new RecordsReport(table, selection, names, options));
        if (selection.showsFlags()) {
            sections.add(new FlagsReport(names));
        }
        if (selection.showsCheck()) {
            sections.add(new IntegrityReport(table, IntegrityChecker.standard(), options.checkAll()));
        }
        sections.add(new ParseErrorReport(table));
    }

    @Override
    public void appendTo(TreeNode root) {
        sections.forEach(s -> s.appendTo(root));
    }
}
