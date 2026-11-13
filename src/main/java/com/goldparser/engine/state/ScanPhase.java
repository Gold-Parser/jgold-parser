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
        LalrAction action = ctx.grammar().lalrState(ctx.currentState()).actionFor(token.symbol().index()).orElse(null);
        return switch (action) {
            case null -> new SyntaxErrorPhase(token);
            case LalrAction.Shift s -> new ShiftPhase(s);
            case LalrAction.Reduce r -> new ReducePhase(r);
            case LalrAction.Accept a -> AcceptPhase.INSTANCE;
            case LalrAction.Goto g -> new SyntaxErrorPhase(token);
        };
    }
}
