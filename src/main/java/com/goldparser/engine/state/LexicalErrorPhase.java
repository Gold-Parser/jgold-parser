package com.goldparser.engine.state;

import com.goldparser.engine.ParseError;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.Token;

/**
 * Terminal phase: the lexer produced an Error token.
 *
 * @param token the error token
 */
public record LexicalErrorPhase(Token token) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        ParseError.LexicalError error = new ParseError.LexicalError(token);
        ctx.finish(new ParseResult.Rejected(error));
        ctx.listener().lexicalError(error);
        return this;
    }
}
