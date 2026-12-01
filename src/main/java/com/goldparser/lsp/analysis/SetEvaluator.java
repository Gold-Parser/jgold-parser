package com.goldparser.lsp.analysis;

import com.goldparser.grammar.MetaToken;
import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.model.CharSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Works out which characters a set of the grammar contains: the sets written in the grammar, the predefined ones and
 * character-code lists such as {@code {#65 .. #70, &7A}}. Answers empty for anything invalid or circular.
 */
public final class SetEvaluator {
    private final GrammarIndex index;

    /** @param index the grammar whose sets are evaluated */
    public SetEvaluator(GrammarIndex index) {
        this.index = index;
    }

    /** @return the characters of the set called {@code name} (a set of the grammar wins over a predefined one) */
    public Optional<CharSet> named(String name) {
        return named(name, new HashSet<>());
    }

    /** @return the characters named by the text inside {@code {}}: a set name or a character-code list */
    public Optional<CharSet> reference(String inner) {
        return reference(inner, new HashSet<>());
    }

    private Optional<CharSet> reference(String inner, Set<String> visiting) {
        String text = inner.strip();
        return text.startsWith("#") || text.startsWith("&") ? codes(text) : named(text, visiting);
    }

    private Optional<CharSet> named(String name, Set<String> visiting) {
        String key = NameKey.of(name);
        List<Occurrence> declarations = index.declarations(NameKind.SET, key);
        if (declarations.isEmpty()) {
            return PredefinedCharSets.find(name);
        }
        if (!visiting.add(key)) {
            return Optional.empty();
        }
        try {
            Statement s = index.statements().get(declarations.get(declarations.size() - 1).statement());
            return expression(index.tokensOf(s).subList(2, s.tokenTo() - s.tokenFrom()), visiting);
        } finally {
            visiting.remove(key);
        }
    }

    private Optional<CharSet> expression(List<MetaToken> toks, Set<String> visiting) {
        if (toks.isEmpty()) {
            return Optional.empty();
        }
        Optional<CharSet> result = term(toks.get(0), visiting);
        for (int k = 1; k + 1 < toks.size() && result.isPresent(); k += 2) {
            MetaToken op = toks.get(k);
            Optional<CharSet> rhs = term(toks.get(k + 1), visiting);
            if (rhs.isEmpty() || !(op.isOp("+") || op.isOp("-"))) {
                return Optional.empty();
            }
            result = Optional.of(op.isOp("+") ? result.get().union(rhs.get()) : result.get().minus(rhs.get()));
        }
        return toks.size() % 2 == 0 ? Optional.empty() : result;
    }

    private Optional<CharSet> term(MetaToken t, Set<String> visiting) {
        return switch (t.kind()) {
            case SETREF -> reference(t.text(), visiting);
            case SETLIT -> Optional.of(CharSet.of(t.text()));
            default -> Optional.empty();
        };
    }

    private static Optional<CharSet> codes(String text) {
        try {
            CharSet result = CharSet.empty();
            for (String item : text.split(",")) {
                int dots = item.indexOf("..");
                result = result.union(dots < 0 ? CharSet.ofChar(code(item))
                        : CharSet.range(code(item.substring(0, dots)), code(item.substring(dots + 2))));
            }
            return Optional.of(result);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static int code(String s) {
        String t = s.strip();
        if (t.startsWith("#")) {
            return Integer.parseInt(t.substring(1).strip());
        }
        if (t.startsWith("&")) {
            return Integer.parseInt(t.substring(1).strip(), 16);
        }
        throw new IllegalArgumentException("expected #n or &hex");
    }
}
