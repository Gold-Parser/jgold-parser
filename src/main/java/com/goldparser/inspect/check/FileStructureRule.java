package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import java.util.Set;

/** The header is one GOLD wrote, and the file could be read to its end. */
public final class FileStructureRule implements IntegrityRule {
    private static final Set<String> KNOWN = Set.of("GOLD Parser Tables/v1.0", "GOLD Parser Tables/v5.0",
            "GOLD Parser Tables/5.0");

    @Override
    public void check(InspectedTable table, Findings findings) {
        table.error().ifPresent(e -> findings.add("File", "parsing stopped: " + e));
        if (!KNOWN.contains(table.header())) {
            findings.add("File", "unknown header \"" + table.header() + "\"");
        }
    }
}
