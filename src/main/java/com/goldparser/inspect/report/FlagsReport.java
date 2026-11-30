package com.goldparser.inspect.report;

import com.goldparser.inspect.flags.LexemeMatch;
import com.goldparser.inspect.flags.RuleFlag;
import com.goldparser.inspect.flags.RuleFlagger;
import com.goldparser.inspect.flags.SingleLexemeFinder;
import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.tree.TreeNode;
import com.goldparser.model.Production;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Single-lexeme terminals and rule simplification flags, both derived from the tables. */
public final class FlagsReport implements ReportSection {
    private final NameResolver names;
    private final SingleLexemeFinder lexemes = new SingleLexemeFinder();
    private final RuleFlagger flagger = new RuleFlagger();

    /** @param names how to write symbols */
    public FlagsReport(NameResolver names) {
        this.names = names;
    }

    @Override
    public void appendTo(TreeNode root) {
        TreeNode n = root.add("Flags (derived from the tables)");
        TreeNode terminals = n.add("Single-lexeme terminals");
        List<LexemeMatch> matches = lexemes.find(names.tables());
        matches.forEach(m -> terminals.add(names.symbol(m.symbol()) + " matches only \"" + m.text() + "\""));
        if (matches.isEmpty()) {
            terminals.add("(none)");
        }
        TreeNode rules = n.add("Rule simplification flags");
        Map<Production, List<RuleFlag>> flagged = flagger.flag(names.tables());
        flagged.forEach((rule, flags) -> rules.add("Rule " + rule.index() + ": " + flags.stream()
                .map(RuleFlag::description).collect(Collectors.joining(", ")) + "  " + names.production(rule)));
        if (flagged.isEmpty()) {
            rules.add("(none)");
        }
    }
}
