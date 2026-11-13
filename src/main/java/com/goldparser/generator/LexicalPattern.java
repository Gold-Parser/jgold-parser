package com.goldparser.generator;

import com.goldparser.grammar.RegexNode;

/**
 * Input of the DFA builder: one terminal and the pattern that recognises it.
 *
 * @param symbolIndex index of the terminal in the symbol table
 * @param name        terminal name (for diagnostics)
 * @param regex       the pattern
 */
public record LexicalPattern(int symbolIndex, String name, RegexNode regex) {
}
