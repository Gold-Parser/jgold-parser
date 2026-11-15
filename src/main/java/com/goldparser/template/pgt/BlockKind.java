package com.goldparser.template.pgt;

import java.util.List;
import java.util.Optional;

/**
 * The block tags of the template language. A block opens with {@code ##TAG} and closes with {@code ##END-TAG}.
 * Loop blocks repeat their body for every item of a table; the others render once. Some tags have a second
 * spelling (the newer {@code PRODUCTIONS} for {@code RULES}, {@code PROPERTIES} for {@code PARAMETERS}).
 */
enum BlockKind {
    PARAMETERS(false, "PARAMETERS", "PROPERTIES"),
    SYMBOL_TABLE(false, "SYMBOL-TABLE"),
    SYMBOLS(true, "SYMBOLS"),
    RULE_TABLE(false, "RULE-TABLE", "PRODUCTION-TABLE"),
    RULES(true, "RULES", "PRODUCTIONS"),
    RULE_SYMBOLS(true, "RULE-SYMBOLS", "PRODUCTION-SYMBOLS"),
    CHAR_SET_TABLE(false, "CHAR-SET-TABLE"),
    CHAR_SETS(true, "CHAR-SETS"),
    CHARS(true, "CHARS"),
    DFA_TABLE(false, "DFA-TABLE"),
    DFA_STATES(true, "DFA-STATES"),
    DFA_EDGES(true, "DFA-EDGES"),
    LALR_TABLE(false, "LALR-TABLE"),
    LALR_STATES(true, "LALR-STATES"),
    LALR_ACTIONS(true, "LALR-ACTIONS"),
    GROUP_TABLE(false, "GROUP-TABLE"),
    GROUPS(true, "GROUPS"),
    NESTED_GROUPS(true, "NESTED-GROUPS");

    private final boolean loop;
    private final List<String> tags;

    BlockKind(boolean loop, String... tags) {
        this.loop = loop;
        this.tags = List.of(tags);
    }

    boolean isLoop() {
        return loop;
    }

    static Optional<BlockKind> forTag(String tag) {
        for (BlockKind k : values()) {
            if (k.tags.contains(tag)) {
                return Optional.of(k);
            }
        }
        return Optional.empty();
    }

    /**
     * Where each block may be placed, as in GOLD Builder: the three loops over symbols, rules and groups may stand
     * alone or inside their table; the loops over character sets, DFA states and LALR states only inside their table;
     * the rest are nested inside their parent loop. Parameters and the tables are top-level only.
     *
     * @param parent the enclosing block, or {@code null} at the top level
     * @return whether this block may be placed there
     */
    boolean mayAppearIn(BlockKind parent) {
        switch (this) {
            case RULE_SYMBOLS: return parent == RULES;
            case CHARS: return parent == CHAR_SETS;
            case DFA_EDGES: return parent == DFA_STATES;
            case LALR_ACTIONS: return parent == LALR_STATES;
            case NESTED_GROUPS: return parent == GROUPS;
            case SYMBOLS: return parent == null || parent == SYMBOL_TABLE;
            case RULES: return parent == null || parent == RULE_TABLE;
            case GROUPS: return parent == null || parent == GROUP_TABLE;
            case CHAR_SETS: return parent == CHAR_SET_TABLE;
            case DFA_STATES: return parent == DFA_TABLE;
            case LALR_STATES: return parent == LALR_TABLE;
            default: return parent == null;
        }
    }
}
