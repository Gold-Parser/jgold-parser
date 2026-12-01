package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.ParameterDocs;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Values after {@code "Parameter" =}: True / False, the nonterminals for the start symbol, the terminals. */
final class ParameterValueCompletion implements CompletionSource {
    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.PARAMETER_VALUE);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        GrammarIndex index = c.analysis().index();
        String parameter = c.statement().name();
        List<Object> out = new ArrayList<>();
        if (parameter.equals("start symbol")) {
            index.namesOf(NameKind.NONTERMINAL).forEach(n -> out.add(CompletionItems.item(c, "<" + n + ">",
                    CompletionItems.CLASS, "nonterminal", "<" + n + ">")));
        } else if (parameter.equals("virtual terminals")) {
            index.namesOf(NameKind.TERMINAL).forEach(n -> out.add(CompletionItems.item(c, n,
                    CompletionItems.ENUM_MEMBER, "terminal", n)));
        } else {
            ParameterDocs.find(parameter).ifPresent(p -> p.values().forEach(v -> out.add(CompletionItems.item(c, v,
                    CompletionItems.VALUE, p.name(), c.quoted() ? v + "'" : "'" + v + "'"))));
        }
        return out;
    }
}
