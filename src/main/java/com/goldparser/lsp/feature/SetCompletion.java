package com.goldparser.lsp.feature;

import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.lsp.analysis.NameKey;
import com.goldparser.lsp.analysis.NameKind;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Character sets: those of the grammar and the predefined ones, inside {@code {}} or as {@code {Name}} in a terminal. */
final class SetCompletion implements CompletionSource {
    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.SET_NAME, CompletionContext.Type.TERMINAL_BODY);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        boolean bare = c.type() == CompletionContext.Type.TERMINAL_BODY;
        Set<String> seen = new HashSet<>();
        List<Object> out = new ArrayList<>();
        for (String n : c.analysis().index().namesOf(NameKind.SET)) {
            seen.add(NameKey.of(n));
            out.add(item(c, n, "set", bare));
        }
        for (String n : PredefinedCharSets.names()) {
            if (seen.add(NameKey.of(n))) {
                out.add(item(c, n, "predefined set", bare));
            }
        }
        return out;
    }

    private static Object item(CompletionContext c, String name, String detail, boolean bare) {
        String text = bare ? "{" + name + "}" : name + (c.closed() ? "" : "}");
        return CompletionItems.item(c, name, CompletionItems.STRUCT, detail, text);
    }
}
