package com.goldparser.engine.state;

import com.goldparser.engine.Token;
import com.goldparser.model.LalrAction;
import com.goldparser.model.SymbolKind;

/** Reads the lookahead and dispatches on the action table entry for (state, token). */
public final class ScanPhase implements ParserPhase {
    /** Shared instance; the phase is stateless. */
    public static final ScanPhase INSTANCE = new ScanPhase();

    private ScanPhase() { }

    @Override
    public ParserPhase execute(ParseContext ctx) {
        Token token = ctx.lookahead();
        if (token.symbol().kind() == SymbolKind.ERROR) {
            return new LexicalErrorPhase(token);
        }
        if (ctx.recovering()) {
            return RecoveryPhase.INSTANCE;
        }
        LalrAction action = ctx.grammar().lalrState(ctx.currentState()).actionFor(token.symbol().index()).orElse(null);
        if (action instanceof LalrAction.Shift s) {
            return new ShiftPhase(s);
        }
        if (action instanceof LalrAction.Reduce r) {
            return new ReducePhase(r);
        }
        if (action instanceof LalrAction.Accept) {
            return AcceptPhase.INSTANCE;
        }
        return new SyntaxErrorPhase(token); // no entry for this token (a goto entry is not valid for a terminal)
    }
}
