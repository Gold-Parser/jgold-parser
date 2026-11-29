package com.goldparser.engine.state;

import com.goldparser.engine.Token;
import com.goldparser.model.SymbolKind;

/**
 * Panic-mode recovery after a syntax error. Tokens are not simply tried against the state the error left behind (that
 * state is what went wrong, and a stray identifier would happily be taken as the next operand). Instead the stack is
 * searched, from the top, for the nearest enclosing state that can shift the lookahead; the stack is popped back to it
 * and parsing resumes there. If there is none, the lookahead is skipped, unless the current state can use it after all.
 * At the end of the input there is nothing left to skip, so the parse ends rejected.
 */
public final class RecoveryPhase implements ParserPhase {
    /** Shared instance; the phase is stateless. */
    public static final RecoveryPhase INSTANCE = new RecoveryPhase();

    private RecoveryPhase() { }

    @Override
    public ParserPhase execute(ParseContext ctx) {
        Token token = ctx.lookahead();
        int depth = ctx.resynchronisationDepth(token);
        if (depth > 0) {
            for (int i = 0; i < depth; i++) {
                ctx.pop();
            }
            ctx.setRecovering(false);
            return ScanPhase.INSTANCE;
        }
        if (ctx.canAct(token)) {
            ctx.setRecovering(false);
            return ScanPhase.INSTANCE;
        }
        if (token.symbol().kind() == SymbolKind.END_OF_FILE) {
            ctx.reject();
            return this;
        }
        ctx.consumeLookahead();
        return ScanPhase.INSTANCE;
    }
}
