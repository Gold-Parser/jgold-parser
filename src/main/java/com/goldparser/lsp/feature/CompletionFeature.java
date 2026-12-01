package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Document;
import java.util.ArrayList;
import java.util.List;

/** {@code textDocument/completion}: context-sensitive names, sets, parameter values and templates. */
public final class CompletionFeature {
    private static final List<CompletionSource> SOURCES = List.of(
            new ParameterNameCompletion(), new ParameterValueCompletion(), new NonTerminalCompletion(),
            new SetCompletion(), new AttributeCompletion(), new RuleBodyCompletion(),
            new StatementStartCompletion());

    private CompletionFeature() { }

    /**
     * @param doc    the document
     * @param offset the cursor
     * @return the completion items (possibly none)
     */
    public static List<Object> complete(Document doc, int offset) {
        CompletionContext context = CompletionContextResolver.resolve(doc.analysis(), offset);
        List<Object> items = new ArrayList<>();
        for (CompletionSource s : SOURCES) {
            if (s.types().contains(context.type())) {
                items.addAll(s.items(context));
            }
        }
        return items;
    }
}
