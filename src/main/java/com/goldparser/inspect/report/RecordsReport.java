package com.goldparser.inspect.report;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.entry.RecordView;
import com.goldparser.inspect.entry.Section;
import com.goldparser.inspect.entry.TableEntry;
import com.goldparser.inspect.select.Selection;
import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.tree.TreeNode;
import java.util.List;

/** The records of a file, in file order or grouped by kind. */
public final class RecordsReport implements ReportSection {
    private final InspectedTable table;
    private final Selection selection;
    private final NameResolver names;
    private final ReportOptions options;

    /**
     * @param table     the file
     * @param selection which records to show
     * @param names     how to write references
     * @param options   the layout
     */
    public RecordsReport(InspectedTable table, Selection selection, NameResolver names, ReportOptions options) {
        this.table = table;
        this.selection = selection;
        this.names = names;
        this.options = options;
    }

    @Override
    public void appendTo(TreeNode root) {
        List<TableEntry> shown = table.entries().stream().filter(selection::accepts).toList();
        if (!options.grouped()) {
            shown.forEach(e -> appendRecord(root, e));
            return;
        }
        for (Section section : Section.values()) {
            List<TableEntry> mine = shown.stream().filter(e -> e.section() == section).toList();
            if (!mine.isEmpty()) {
                TreeNode group = root.add(section.title() + " (" + mine.size() + ")");
                mine.forEach(e -> appendRecord(group, e));
            }
        }
    }

    private void appendRecord(TreeNode parent, TableEntry entry) {
        RecordView view = entry.view(names);
        TreeNode node = parent.add(view.title());
        view.lines().forEach(node::add);
        if (options.raw()) {
            node.add(RawFieldsNode.of(entry.source()));
        }
    }
}
