package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.entry.CountsEntry;
import com.goldparser.inspect.table.Tables;
import java.util.List;
import java.util.Map;

/** The table-count record matches the tables, and no index is beyond the declared size. */
public final class DeclaredCountsRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        Tables t = table.tables();
        int[] declared = t.declaredCounts();
        List<Map<Integer, ?>> tables = List.of(t.symbols(), t.charSets(), t.productions(), t.dfaStates(),
                t.lalrStates(), t.groups());
        for (int k = 0; k < declared.length && k < tables.size(); k++) {
            String name = CountsEntry.TABLES.get(k);
            int size = declared[k];
            if (tables.get(k).size() != size) {
                findings.add("Table counts", name + ": declared " + size + ", present " + tables.get(k).size());
            }
            tables.get(k).keySet().stream().filter(i -> i < 0 || i >= size).forEach(i ->
                    findings.add("Index out of range", name + " index " + i + " is not below the declared " + size));
        }
    }
}
