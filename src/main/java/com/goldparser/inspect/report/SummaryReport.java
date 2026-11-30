package com.goldparser.inspect.report;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.entry.Section;
import com.goldparser.inspect.entry.SymbolEntry;
import com.goldparser.inspect.entry.TableEntry;
import com.goldparser.inspect.tree.TreeNode;
import com.goldparser.io.TableFormat;
import com.goldparser.model.SymbolKind;
import java.util.Map;
import java.util.TreeMap;

/** The file's header, the number of records in each table and whether the file could be read to its end. */
public final class SummaryReport implements ReportSection {
    private final InspectedTable table;

    /** @param table the file */
    public SummaryReport(InspectedTable table) {
        this.table = table;
    }

    @Override
    public void appendTo(TreeNode root) {
        TreeNode n = root.add("Summary");
        n.add("Header: " + table.header() + " (" + table.format() + ")");
        n.add("Records read: " + table.entries().size());
        TreeNode counts = n.add("Tables");
        if (table.format() == TableFormat.EGT) {
            counts.add("Properties: " + count(Section.PARAMETERS));
        }
        TreeNode symbols = counts.add("Symbols: " + count(Section.SYMBOLS));
        symbolsByKind().forEach((kind, c) -> symbols.add(kind + ": " + c));
        counts.add("Character sets: " + count(Section.CHARSETS));
        counts.add("Rules: " + count(Section.RULES));
        counts.add("DFA states: " + count(Section.DFA));
        counts.add("LALR states: " + count(Section.LALR));
        if (table.format() == TableFormat.EGT) {
            counts.add("Groups: " + count(Section.GROUPS));
        }
        n.add(table.error().isEmpty() ? "Parsing: complete" : "Parsing: stopped early");
    }

    private long count(Section section) {
        return table.entries().stream().filter(e -> e.section() == section && !e.isMalformed()).count();
    }

    private Map<SymbolKind, Integer> symbolsByKind() {
        Map<SymbolKind, Integer> perKind = new TreeMap<>();
        for (TableEntry e : table.entries()) {
            if (e instanceof SymbolEntry s) {
                perKind.merge(s.symbol().kind(), 1, Integer::sum);
            }
        }
        return perKind;
    }
}
