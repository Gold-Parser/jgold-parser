package com.goldparser.template.pgt;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.template.NameWords;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Creates the constant names behind {@code %ID%}. Rules:
 * <ul>
 *   <li>a symbol is named {@code prefix + separator + name}, e.g. {@code Symbol_AddExp};</li>
 *   <li>a symbol whose name has no letters or digits is spelled out: {@code -} is {@code Minus},
 *       {@code <=} is {@code Lteq};</li>
 *   <li>a rule is named after its head followed by the terminals of its body, e.g. {@code Rule_AddExp_Plus};
 *       nonterminals in the body are left out;</li>
 *   <li>a name that is already taken gets {@code 2}, {@code 3}, ... appended.</li>
 * </ul>
 */
final class IdentifierGenerator {
    private final RenderSettings settings;

    IdentifierGenerator(RenderSettings settings) {
        this.settings = settings;
    }

    /** @return one identifier per symbol, in symbol table order */
    List<String> symbolIds(CompiledGrammar grammar) {
        List<String> ids = new ArrayList<>();
        for (Symbol s : grammar.symbols()) {
            ids.add(compose(settings.symbolPrefix(), List.of(nameWord(s.name()))));
        }
        return unique(ids);
    }

    /** @return one identifier per production, in production table order */
    List<String> ruleIds(CompiledGrammar grammar) {
        List<String> ids = new ArrayList<>();
        for (Production p : grammar.productions()) {
            List<String> parts = new ArrayList<>();
            parts.add(nameWord(grammar.symbol(p.head()).name()));
            for (int index : p.body()) {
                Symbol s = grammar.symbol(index);
                if (s.isTerminalLike()) {
                    parts.add(nameWord(s.name()));
                }
            }
            ids.add(compose(settings.rulePrefix(), parts));
        }
        return unique(ids);
    }

    private String compose(String prefix, List<String> parts) {
        List<String> all = new ArrayList<>();
        if (!prefix.isEmpty()) {
            all.add(cased(prefix));
        }
        all.addAll(parts);
        return String.join(settings.idSeparator(), all);
    }

    private List<String> unique(List<String> ids) {
        Set<String> used = new HashSet<>();
        List<String> result = new ArrayList<>();
        for (String id : ids) {
            String candidate = id;
            for (int n = 2; !used.add(candidate); n++) {
                candidate = id + settings.idSeparator() + n;
            }
            result.add(candidate);
        }
        return result;
    }

    private String nameWord(String name) {
        boolean hasAlphanumeric = name.chars().anyMatch(Character::isLetterOrDigit);
        if (!hasAlphanumeric) {
            return spellOut(name);
        }
        StringBuilder sb = new StringBuilder();
        for (String word : name.split("[^\\p{L}\\p{Nd}]+")) {
            if (!word.isEmpty()) {
                sb.append(cased(word));
            }
        }
        return sb.toString();
    }

    private String spellOut(String name) {
        return cased(NameWords.spellOut(name));
    }

    private String cased(String word) {
        return applyCase(settings.idCase(), word);
    }

    /** @return {@code word} written in the given case; shared with the Pebble converter for static prefixes */
    static String applyCase(IdCase idCase, String word) {
        switch (idCase) {
            case UPPER: return word.toUpperCase(Locale.ROOT);
            case LOWER: return word.toLowerCase(Locale.ROOT);
            case PROPER:
                boolean uniform = word.equals(word.toUpperCase(Locale.ROOT)) || word.equals(word.toLowerCase(Locale.ROOT));
                String rest = uniform ? word.substring(1).toLowerCase(Locale.ROOT) : word.substring(1);
                return word.substring(0, 1).toUpperCase(Locale.ROOT) + rest;
            default: return word;
        }
    }
}
