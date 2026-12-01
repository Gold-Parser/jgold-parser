package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKey;
import com.goldparser.lsp.analysis.NameKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** In a rule's body: the grammar's nonterminals (with their brackets) and terminals. */
final class RuleBodyCompletion implements CompletionSource {
    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.RULE_BODY);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        GrammarIndex index = c.analysis().index();
        List<Object> out = new ArrayList<>();
        for (String n : index.namesOf(NameKind.NONTERMINAL)) {
            int rules = index.rulesOf(NameKey.of(n)).size();
            out.add(CompletionItems.item(c, "<" + n + ">", CompletionItems.CLASS,
                    "nonterminal, " + rules + (rules == 1 ? " rule" : " rules"), "<" + n + ">"));
        }
        for (String n : index.namesOf(NameKind.TERMINAL)) {
            if (!GrammarIndex.isGroupTerminal(NameKey.of(n)) && n.indexOf(' ') < 0) {
                out.add(CompletionItems.item(c, n, CompletionItems.ENUM_MEMBER, "terminal", n));
            }
        }
        return out;
    }
}
