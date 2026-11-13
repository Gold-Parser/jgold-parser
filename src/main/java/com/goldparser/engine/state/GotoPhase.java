package com.goldparser.engine.state;

import com.goldparser.engine.Reduction;
import com.goldparser.model.LalrAction;

/**
 * After a reduction: pushes the reduction on the state given by the goto entry for its head symbol.
 *
 * @param reduction the reduction just built
 */
public record GotoPhase(Reduction reduction) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        int head = reduction.head().index();
        LalrAction action = ctx.grammar().lalrState(ctx.currentState()).actionFor(head)
                .orElseThrow(() -> new IllegalStateException("Corrupt tables: no goto for " + reduction.head().name()
                        + " in state " + ctx.currentState()));
        if (!(action instanceof LalrAction.Goto g)) {
            throw new IllegalStateException("Corrupt tables: expected goto, found " + action);
        }
        ctx.push(new ParseContext.StackEntry(g.target(), reduction));
        return ScanPhase.INSTANCE;
    }
}
