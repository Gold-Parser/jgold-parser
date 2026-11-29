package com.goldparser.engine.state;

/**
 * State pattern for the runtime LALR pushdown automaton. Each phase performs one step on the
 * {@link ParseContext} and returns the next phase. Terminal phases (accept, or an error that ends the parse) store the
 * result in the context. The hierarchy is sealed: Scan, Shift, Reduce, Goto, Accept, SyntaxError, LexicalError,
 * Recovery.
 */
public sealed interface ParserPhase
        permits ScanPhase, ShiftPhase, ReducePhase, GotoPhase, AcceptPhase, SyntaxErrorPhase, LexicalErrorPhase,
                RecoveryPhase {

    /**
     * @param context mutable parse state
     * @return the next phase
     */
    ParserPhase execute(ParseContext context);
}
