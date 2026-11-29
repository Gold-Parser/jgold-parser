package com.goldparser.grammar;

import com.goldparser.engine.Position;
import java.util.List;

/**
 * One production of a grammar definition.
 *
 * @param head head nonterminal name (without angle brackets)
 * @param body symbol references, empty for a nullable production
 * @param headStart where the head is written in the grammar source, or {@code null} if unknown
 * @param headEnd   end of the head (exclusive), or {@code null}
 */
public record ProductionDef(String head, List<SymbolRef> body, Position headStart, Position headEnd) {
    public ProductionDef {
        body = List.copyOf(body);
    }

    /** A production without source location. */
    public ProductionDef(String head, List<SymbolRef> body) {
        this(head, body, null, null);
    }
}
