package com.goldparser.grammar;

import com.goldparser.model.SymbolKind;

/**
 * A terminal declared in a grammar definition.
 *
 * @param name    terminal name
 * @param regex   its pattern, or {@code null} for virtual terminals and group containers
 * @param kind    TERMINAL, NOISE, GROUP_START or GROUP_END
 * @param virtual {@code true} if the lexer DFA must not recognise it
 */
public record TerminalDef(String name, RegexNode regex, SymbolKind kind, boolean virtual) {
}
