package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.NameKey;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Names and values inside the braces of {@code Terminal @= { Type = Noise }} and {@code Group @= { ... }}. */
final class AttributeCompletion implements CompletionSource {
    private static final Map<String, List<String>> TERMINAL_KEYS = Map.of(
            "Type", List.of("Content", "Noise"),
            "Source", List.of("Lexer", "Virtual"));
    private static final Map<String, List<String>> GROUP_KEYS = Map.of(
            "Advance", List.of("Token", "Character"),
            "Ending", List.of("Open", "Closed"),
            "Nesting", List.of("All", "None", "Self"));
    private static final Pattern KEY_BEFORE_EQUALS = Pattern.compile("([A-Za-z]+)\\s*=\\s*$");

    @Override
    public Set<CompletionContext.Type> types() {
        return Set.of(CompletionContext.Type.ATTRIBUTE_KEY, CompletionContext.Type.ATTRIBUTE_VALUE);
    }

    @Override
    public List<Object> items(CompletionContext c) {
        Map<String, List<String>> keys = isGroup(c) ? GROUP_KEYS : TERMINAL_KEYS;
        List<Object> out = new ArrayList<>();
        if (c.type() == CompletionContext.Type.ATTRIBUTE_KEY) {
            keys.keySet().stream().sorted().forEach(k -> out.add(CompletionItems.item(c, k,
                    CompletionItems.PROPERTY, isGroup(c) ? "group attribute" : "terminal attribute", k + " = ")));
            return out;
        }
        String before = c.analysis().text().substring(0, c.replace().start());
        Matcher m = KEY_BEFORE_EQUALS.matcher(before);
        if (m.find()) {
            String key = m.group(1);
            keys.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(key)).findFirst()
                    .ifPresent(e -> e.getValue().forEach(v -> out.add(CompletionItems.item(c, v,
                            CompletionItems.KEYWORD, e.getKey(), v))));
        }
        return out;
    }

    /** The attribute list is for a lexical group when the name has no terminal of its own, only Start / End / Line. */
    private static boolean isGroup(CompletionContext c) {
        String key = NameKey.of(c.statement().name());
        List<Occurrence> declarations = c.analysis().index().declarations(NameKind.TERMINAL, key);
        return !declarations.isEmpty() && declarations.stream().anyMatch(d -> !d.key().equals(key));
    }
}
