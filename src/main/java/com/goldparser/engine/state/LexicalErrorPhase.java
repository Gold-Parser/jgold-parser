package com.goldparser.engine.state;

import com.goldparser.engine.ParseError;
import com.goldparser.engine.Token;

/**
 * The lexer produced an Error token. Lexical errors are always reported; the token is dropped and parsing goes on
 * (syntax errors right after it are treated as cascades), unless the error limit is reached.
 *
 * @param token the error token
 */
public record LexicalErrorPhase(Token token) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        ParseError.LexicalError error = new ParseError.LexicalError(token);
        ctx.report(error);
        ctx.listener().lexicalError(error);
        ctx.armSuppression();
        if (ctx.limitReached()) {
            ctx.reject();
            return this;
        }
        ctx.consumeLookahead();
        return ScanPhase.INSTANCE;
    }
}
