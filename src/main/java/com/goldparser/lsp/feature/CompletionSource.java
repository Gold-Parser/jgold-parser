package com.goldparser.lsp.feature;

import java.util.List;
import java.util.Set;

/** Offers completion items for some kinds of {@link CompletionContext}. */
interface CompletionSource {
    /** @return the contexts this source answers */
    Set<CompletionContext.Type> types();

    /** @return the LSP completion items for the context */
    List<Object> items(CompletionContext context);
}
