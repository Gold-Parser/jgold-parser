package com.goldparser.template.pgt;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import com.goldparser.template.NameWords;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Creates the constant names behind {@code %ID%}, following GOLD Builder:
 * <ul>
 *   <li>a symbol is named {@code prefix + separator + name}; the name goes through
 *       {@link NameWords#identifier(String, boolean)} (spaces dropped, punctuation spelled out: {@code -} is
 *       {@code Minus}, {@code <=} is {@code LtEq}) and then through the {@link IdCase};</li>
 *   <li>a rule is named after its head followed, unless {@code ##ID-USE-RULE-BODY False}, by the <em>content</em>
 *       terminals of its body, each preceded by the separator: {@code Rule_AddExp_Plus}. Rule heads drop hyphens;
 *       nonterminals, noise and group symbols in the body are left out;</li>
 *   <li>a prefix is converted the same way and followed by the separator;</li>
 *   <li>a name that is already taken, ignoring letter case, gets {@code 2}, {@code 3}, ... appended directly (no
 *       separator), the first number that is free.</li>
 * </ul>
 * Because the case is applied to the identifier as a whole, {@link IdCase#PROPER} gives {@code Addexp} for
 * {@code Add Exp}; with the default, {@link IdCase#AS_IS}, the result is {@code AddExp}.
 */
final class IdentifierGenerator {
    private final RenderSettings settings;

    IdentifierGenerator(RenderSettings settings) {
        this.settings = settings;
    }

    /** @return one identifier per symbol, in symbol table order */
    List<String> symbolIds(CompiledGrammar grammar) {
        String prefix = prefix(settings, settings.symbolPrefix());
        List<String> ids = new ArrayList<>();
        for (Symbol s : grammar.symbols()) {
            ids.add(prefix + settings.idCase().apply(NameWords.identifier(s.name(), false)));
        }
        return unique(ids);
    }

    /** @return one identifier per production, in production table order */
    List<String> ruleIds(CompiledGrammar grammar) {
        String prefix = prefix(settings, settings.rulePrefix());
        List<String> ids = new ArrayList<>();
        for (Production p : grammar.productions()) {
            StringBuilder id = new StringBuilder(prefix)
                    .append(settings.idCase().apply(NameWords.identifier(grammar.symbol(p.head()).name(), true)));
            if (settings.idUseRuleBody()) {
                for (int index : p.body()) {
                    Symbol s = grammar.symbol(index);
                    if (s.kind() == SymbolKind.TERMINAL) {
                        id.append(settings.idSeparator())
                                .append(settings.idCase().apply(NameWords.identifier(s.name(), false)));
                    }
                }
            }
            ids.add(id.toString());
        }
        return unique(ids);
    }

    /**
     * @param settings  the identifier settings
     * @param rawPrefix {@code ##ID-SYMBOL-PREFIX} or {@code ##ID-RULE-PREFIX}
     * @return the converted prefix followed by the separator, or an empty string when there is no prefix
     */
    static String prefix(RenderSettings settings, String rawPrefix) {
        return rawPrefix.isEmpty()
                ? "" : settings.idCase().apply(NameWords.identifier(rawPrefix, false)) + settings.idSeparator();
    }

    /** Makes names unique the way GOLD does: compare ignoring case, append the first free number from 2. */
    private static List<String> unique(List<String> ids) {
        Set<String> used = new HashSet<>();
        List<String> result = new ArrayList<>();
        for (String id : ids) {
            String candidate = id;
            for (int n = 2; !used.add(candidate.toLowerCase(Locale.ROOT)); n++) {
                candidate = id + n;
            }
            result.add(candidate);
        }
        return result;
    }
}
