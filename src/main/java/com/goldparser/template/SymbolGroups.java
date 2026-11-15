package com.goldparser.template;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Symbol;
import java.util.List;
import java.util.OptionalInt;

/** Which lexical group a symbol belongs to, as GOLD Builder reports it to templates. */
public final class SymbolGroups {
    /** The {@code Kind} GOLD reports for the start symbol of a {@code Comment Line} group (a pre-groups engine type). */
    public static final int LEGACY_COMMENT_LINE_KIND = 6;

    private SymbolGroups() { }

    /**
     * @param grammar     the grammar
     * @param symbolIndex a symbol index
     * @return the index of the first group that has this symbol as its container, start or end symbol
     */
    public static OptionalInt groupOf(CompiledGrammar grammar, int symbolIndex) {
        List<LexicalGroup> groups = grammar.groups();
        for (int i = 0; i < groups.size(); i++) {
            LexicalGroup g = groups.get(i);
            if (g.containerSymbol() == symbolIndex || g.startSymbol() == symbolIndex || g.endSymbol() == symbolIndex) {
                return OptionalInt.of(i);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * @param grammar the grammar
     * @param symbol  a symbol
     * @return the symbol's {@code Kind}: its type code, except {@link #LEGACY_COMMENT_LINE_KIND} for the start symbol
     *         of a group named {@code Comment Line}
     */
    public static int kind(CompiledGrammar grammar, Symbol symbol) {
        OptionalInt group = groupOf(grammar, symbol.index());
        if (group.isPresent()) {
            LexicalGroup g = grammar.groups().get(group.getAsInt());
            if (g.startSymbol() == symbol.index() && g.name().equalsIgnoreCase("Comment Line")) {
                return LEGACY_COMMENT_LINE_KIND;
            }
        }
        return symbol.kind().code();
    }
}
