package com.goldparser.grammar;

import com.goldparser.engine.Position;
import com.goldparser.model.SymbolKind;

/**
 * A terminal declared in a grammar definition.
 *
 * @param name    terminal name
 * @param regex   its pattern, or {@code null} for virtual terminals and group containers
 * @param kind    TERMINAL, NOISE, GROUP_START or GROUP_END
 * @param virtual {@code true} if the lexer DFA must not recognise it
 * @param start   where the name is written in the grammar source, or {@code null} if unknown
 * @param end     end of the name (exclusive), or {@code null}
 */
public record TerminalDef(String name, RegexNode regex, SymbolKind kind, boolean virtual, Position start,
                          Position end) {

    /** A terminal without source location. */
    public TerminalDef(String name, RegexNode regex, SymbolKind kind, boolean virtual) {
        this(name, regex, kind, virtual, null, null);
    }
}
