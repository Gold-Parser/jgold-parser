package com.goldparser.lsp.analysis;

/**
 * A symbol in the body of a rule.
 *
 * @param nonTerminal whether it is a nonterminal
 * @param name        its name; a quoted literal keeps no quotes
 * @param literal     whether it was written as a quoted literal
 */
public record RuleSymbol(boolean nonTerminal, String name, boolean literal) {

    /** @return the name the way rules show it: {@code <Name>}, {@code 'text'} or a terminal's name */
    public String display() {
        return nonTerminal ? "<" + name + ">" : literal ? "'" + name + "'" : name;
    }
}
