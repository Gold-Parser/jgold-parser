package com.goldparser.template.pgt;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final Map<Character, String> PUNCTUATION = Map.ofEntries(
            Map.entry('!', "Exclam"), Map.entry('"', "Quote"), Map.entry('#', "Num"), Map.entry('$', "Dollar"),
            Map.entry('%', "Percent"), Map.entry('&', "Amp"), Map.entry('\'', "Apos"), Map.entry('(', "Lparen"),
            Map.entry(')', "Rparen"), Map.entry('*', "Times"), Map.entry('+', "Plus"), Map.entry(',', "Comma"),
            Map.entry('-', "Minus"), Map.entry('.', "Dot"), Map.entry('/', "Div"), Map.entry(':', "Colon"),
            Map.entry(';', "Semi"), Map.entry('<', "Lt"), Map.entry('=', "Eq"), Map.entry('>', "Gt"),
            Map.entry('?', "Question"), Map.entry('@', "At"), Map.entry('[', "Lbracket"),
            Map.entry(']', "Rbracket"), Map.entry('\\', "Backslash"), Map.entry('^', "Caret"),
            Map.entry('_', "Underscore"), Map.entry('`', "Grave"), Map.entry('{', "Lbrace"),
            Map.entry('|', "Pipe"), Map.entry('}', "Rbrace"), Map.entry('~', "Tilde"));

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
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isWhitespace(c)) {
                continue;
            }
            String word = PUNCTUATION.getOrDefault(c, "X" + Integer.toHexString(c));
            sb.append(sb.length() == 0 ? word : word.toLowerCase(Locale.ROOT));
        }
        return cased(sb.toString());
    }

    private String cased(String word) {
        switch (settings.idCase()) {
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
