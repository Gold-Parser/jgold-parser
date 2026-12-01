package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.ParameterDocs;
import java.util.List;
import java.util.Set;

/** The names GOLD knows for {@code "Parameter" = ...}, inside the quotes. */
final class ParameterNameCompletion implements CompletionSource {
    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.PARAMETER_NAME);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        return ParameterDocs.all().stream()
                .map(p -> (Object) CompletionItems.item(c, p.name(), CompletionItems.PROPERTY, p.description(),
                        p.name() + (c.closed() ? "" : "\"")))
                .toList();
    }
}
