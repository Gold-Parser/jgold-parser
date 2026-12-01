package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.ParameterDocs;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** At the start of a line: templates for each kind of definition. */
final class StatementStartCompletion implements CompletionSource {
    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.STATEMENT_START);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        List<Object> out = new ArrayList<>();
        for (ParameterDocs.Parameter p : ParameterDocs.all()) {
            String value = p.name().equals("Start Symbol") ? "<${1:Start}>"
                    : p.values().isEmpty() ? "'${1}'" : "'${1|" + String.join(",", p.values()) + "|}'";
            out.add(CompletionItems.snippet(c, "\"" + p.name() + "\"", p.description(),
                    "\"" + p.name() + "\" = " + value));
        }
        out.add(CompletionItems.snippet(c, "<Rule> ::=", "nonterminal rule", "<${1:Name}> ::= $0"));
        out.add(CompletionItems.snippet(c, "{Set} =", "character set", "{${1:Name}} = $0"));
        out.add(CompletionItems.snippet(c, "Terminal =", "terminal", "${1:Name} = $0"));
        out.add(CompletionItems.snippet(c, "Terminal @= { }", "terminal attributes",
                "${1:Name} @= { ${2|Type = Noise,Source = Virtual|} }"));
        return out;
    }
}
