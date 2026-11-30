package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import java.util.List;

/** Runs a set of {@link IntegrityRule}s over a file. */
public final class IntegrityChecker {
    private final List<IntegrityRule> rules;

    /** @param rules the checks to run, in report order */
    public IntegrityChecker(List<IntegrityRule> rules) {
        this.rules = List.copyOf(rules);
    }

    /** @return a checker with all the rules this inspector knows */
    public static IntegrityChecker standard() {
        return new IntegrityChecker(List.of(new FileStructureRule(), new DuplicateIndexRule(),
                new MalformedRecordRule(), new SpecialSymbolsRule(), new DeclaredCountsRule(),
                new InitialStatesRule(), new RuleReferencesRule(), new DfaReferencesRule(),
                new LalrReferencesRule(), new GroupReferencesRule()));
    }

    /**
     * @param table the file
     * @return the problems found
     */
    public Findings check(InspectedTable table) {
        Findings findings = new Findings();
        rules.forEach(r -> r.check(table, findings));
        return findings;
    }
}
