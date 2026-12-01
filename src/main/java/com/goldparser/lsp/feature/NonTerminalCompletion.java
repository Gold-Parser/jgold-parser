package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKey;
import com.goldparser.lsp.analysis.NameKind;
import java.util.List;
import java.util.Set;

/** The nonterminals defined in the grammar, after {@code <}. */
final class NonTerminalCompletion implements CompletionSource {
    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.NONTERMINAL_NAME);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        GrammarIndex index = c.analysis().index();
        return index.namesOf(NameKind.NONTERMINAL).stream().map(n -> {
            int rules = index.rulesOf(NameKey.of(n)).size();
            return (Object) CompletionItems.item(c, n, CompletionItems.CLASS,
                    "nonterminal, " + rules + (rules == 1 ? " rule" : " rules"), n + (c.closed() ? "" : ">"));
        }).toList();
    }
}
