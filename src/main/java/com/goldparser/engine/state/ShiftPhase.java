package com.goldparser.engine.state;

import com.goldparser.engine.Token;
import com.goldparser.model.LalrAction;

/**
 * Pushes the lookahead token and moves to the target state.
 *
 * @param action the shift entry being executed
 */
public record ShiftPhase(LalrAction.Shift action) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        Token token = ctx.lookahead();
        ctx.push(new ParseContext.StackEntry(action.target(), token));
        ctx.consumeLookahead();
        ctx.tokenShifted();
        ctx.listener().shifted(token, action.target());
        return ScanPhase.INSTANCE;
    }
}
