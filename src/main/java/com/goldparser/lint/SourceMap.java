package com.goldparser.lint;

import com.goldparser.engine.Position;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.ProductionDef;
import com.goldparser.grammar.TerminalDef;
import java.util.HashMap;
import java.util.Map;

/** Where things of a grammar are written in its {@code .grm} source; every lookup may answer {@code null}. */
final class SourceMap {
    /** A span of source text, end exclusive. */
    record Span(Position start, Position end) { }

    private final GrammarDefinition def;
    private final Map<String, Span> terminals = new HashMap<>();

    SourceMap(GrammarDefinition def) {
        this.def = def;
        for (TerminalDef t : def.terminals()) {
            if (t.start() != null) {
                terminals.put(t.name(), new Span(t.start(), t.end()));
            }
        }
    }

    Span terminal(String name) {
        return terminals.get(name);
    }

    /** The head of production {@code p}. */
    Span head(int p) {
        ProductionDef d = def.productions().get(p);
        return d.headStart() == null ? null : new Span(d.headStart(), d.headEnd());
    }

    /** The body of production {@code p}, or its head when the body is empty. */
    Span rule(int p) {
        ProductionDef d = def.productions().get(p);
        if (!d.body().isEmpty() && d.body().get(0).start() != null) {
            return new Span(d.body().get(0).start(), d.body().get(d.body().size() - 1).end());
        }
        return head(p);
    }

    /** Body symbol {@code k} of production {@code p}. */
    Span symbol(int p, int k) {
        var body = def.productions().get(p).body();
        return k < body.size() && body.get(k).start() != null ? new Span(body.get(k).start(), body.get(k).end()) : null;
    }
}
