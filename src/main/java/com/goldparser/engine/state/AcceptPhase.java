package com.goldparser.engine.state;

import com.goldparser.engine.ParseNode;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.Reduction;

/** Terminal phase: the start symbol's reduction on top of the stack is the result. */
public final class AcceptPhase implements ParserPhase {
    /** Shared instance; the phase is stateless. */
    public static final AcceptPhase INSTANCE = new AcceptPhase();

    private AcceptPhase() { }

    @Override
    public ParserPhase execute(ParseContext ctx) {
        ParseNode node = ctx.top().node();
        if (!(node instanceof Reduction root)) {
            throw new IllegalStateException("Corrupt tables: accept without a start reduction");
        }
        if (ctx.hasErrors()) {   // recovered from earlier errors: the tree is not trustworthy
            ctx.reject();
            return this;
        }
        ctx.finish(new ParseResult.Accepted(root));
        ctx.listener().accepted(root);
        return this;
    }
}
