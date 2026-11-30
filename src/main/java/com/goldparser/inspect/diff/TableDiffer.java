package com.goldparser.inspect.diff;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.entry.MatchMode;
import com.goldparser.inspect.entry.RecordView;
import com.goldparser.inspect.entry.Section;
import com.goldparser.inspect.entry.TableEntry;
import com.goldparser.inspect.select.Selection;
import com.goldparser.inspect.table.CharSetFormatter;
import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.tree.TreeNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Compares two files record by record. Records only in B are marked {@code [+]}, records only in A {@code [-]},
 * and records that differ {@code [~]} with the lines of A marked {@code -} and those of B marked {@code +}.
 */
public final class TableDiffer {
    private final Selection selection;
    private final MatchMode mode;
    private final boolean byName;

    /**
     * @param selection which records to compare
     * @param mode      how records are paired
     * @param byName    write names instead of bare indices
     */
    public TableDiffer(Selection selection, MatchMode mode, boolean byName) {
        this.selection = selection;
        this.mode = mode;
        this.byName = byName;
    }

    /**
     * @param a    the first file
     * @param b    the second file
     * @param root the node the differences are added below
     * @return whether any record differs, or either file could not be read to its end
     */
    public boolean diff(InspectedTable a, InspectedTable b, TreeNode root) {
        NameResolver namesA = NameResolver.of(a.tables(), byName, CharSetFormatter.full());
        NameResolver namesB = NameResolver.of(b.tables(), byName, CharSetFormatter.full());
        EntryIndex left = new EntryIndex(a, selection, mode, namesA);
        EntryIndex right = new EntryIndex(b, selection, mode, namesB);
        boolean differs = false;
        for (Section section : Section.values()) {
            TreeNode node = new TreeNode(section.title());
            compareSection(left.section(section), right.section(section), namesA, namesB, node);
            if (!node.isLeaf()) {
                root.add(node);
                differs = true;
            }
        }
        differs |= a.error().isPresent() || b.error().isPresent();
        a.error().ifPresent(e -> root.add("!! A stopped parsing: " + e));
        b.error().ifPresent(e -> root.add("!! B stopped parsing: " + e));
        if (!differs) {
            root.add("no differences");
        }
        return differs;
    }

    private void compareSection(Map<String, TableEntry> a, Map<String, TableEntry> b, NameResolver namesA,
                                NameResolver namesB, TreeNode node) {
        a.forEach((key, entryA) -> {
            TableEntry entryB = b.get(key);
            if (entryB == null) {
                node.add("[-] " + entryA.view(namesA).label());
            } else {
                addChange(entryA, entryB, namesA, namesB, node);
            }
        });
        b.forEach((key, entryB) -> {
            if (!a.containsKey(key)) {
                node.add("[+] " + entryB.view(namesB).label());
            }
        });
    }

    private void addChange(TableEntry a, TableEntry b, NameResolver namesA, NameResolver namesB, TreeNode parent) {
        LineDelta delta = LineDelta.between(comparable(a, namesA), comparable(b, namesB));
        if (!delta.isEmpty()) {
            TreeNode n = parent.add("[~] " + a.view(namesA).label());
            delta.onlyInA().forEach(line -> n.add("- " + line));
            delta.onlyInB().forEach(line -> n.add("+ " + line));
        }
    }

    /** The label, the detail lines and, when records are paired by name, the index. */
    private List<String> comparable(TableEntry entry, NameResolver names) {
        RecordView view = entry.view(names);
        List<String> lines = new ArrayList<>();
        lines.add(view.label());
        lines.addAll(view.lines());
        if (mode == MatchMode.BY_NAME) {
            entry.index().ifPresent(i -> lines.add("index " + i));
        }
        return lines;
    }
}
