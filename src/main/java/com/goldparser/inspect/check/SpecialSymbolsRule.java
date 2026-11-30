package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.model.SymbolKind;

/** There is exactly one EOF and one Error symbol. */
public final class SpecialSymbolsRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        expectOne(table, findings, SymbolKind.END_OF_FILE, "EOF");
        expectOne(table, findings, SymbolKind.ERROR, "Error");
    }

    private void expectOne(InspectedTable table, Findings findings, SymbolKind kind, String name) {
        long n = table.tables().symbols().values().stream().filter(s -> s.kind() == kind).count();
        if (n != 1) {
            findings.add("Symbols", "expected one " + name + " symbol, found " + n);
        }
    }
}
