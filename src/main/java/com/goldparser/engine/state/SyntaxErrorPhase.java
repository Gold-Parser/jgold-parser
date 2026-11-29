package com.goldparser.engine.state;

import com.goldparser.engine.ParseError;
import com.goldparser.engine.Token;
import com.goldparser.model.LalrAction;
import com.goldparser.model.Symbol;
import java.util.ArrayList;
import java.util.List;

/**
 * The token is not valid here. Reports every terminal the table would have accepted (unless the error is only a
 * cascade of an earlier one), then hands over to {@link RecoveryPhase}; the parse ends when the error limit is hit.
 *
 * @param token the offending token
 */
public record SyntaxErrorPhase(Token token) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        if (!ctx.suppressing()) {
            List<Symbol> expected = new ArrayList<>();
            for (LalrAction a : ctx.grammar().lalrState(ctx.currentState()).actions()) {
                if (!(a instanceof LalrAction.Goto)) {
                    expected.add(ctx.grammar().symbol(a.symbolId()));
                }
            }
            ParseError.SyntaxError error = new ParseError.SyntaxError(token, expected, ctx.previousToken());
            ctx.report(error);
            ctx.listener().syntaxError(error);
        }
        ctx.armSuppression();
        ctx.setRecovering(true);
        if (ctx.limitReached()) {
            ctx.reject();
            return this;
        }
        return RecoveryPhase.INSTANCE;
    }
}
