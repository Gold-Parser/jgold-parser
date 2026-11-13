package com.goldparser.engine.state;

import com.goldparser.engine.ParseError;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.Token;
import com.goldparser.model.LalrAction;
import com.goldparser.model.Symbol;
import java.util.ArrayList;
import java.util.List;

/**
 * Terminal phase: the token is not valid here. Collects the acceptable terminals for the message.
 *
 * @param token the offending token
 */
public record SyntaxErrorPhase(Token token) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        List<Symbol> expected = new ArrayList<>();
        for (LalrAction a : ctx.grammar().lalrState(ctx.currentState()).actions()) {
            if (!(a instanceof LalrAction.Goto)) {
                expected.add(ctx.grammar().symbol(a.symbolId()));
            }
        }
        ParseError.SyntaxError error = new ParseError.SyntaxError(token, expected);
        ctx.finish(new ParseResult.Rejected(error));
        ctx.listener().syntaxError(error);
        return this;
    }
}
