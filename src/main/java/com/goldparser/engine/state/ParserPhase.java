package com.goldparser.engine.state;

/**
 * State pattern for the runtime LALR pushdown automaton. Each phase performs one step on the
 * {@link ParseContext} and returns the next phase. Terminal phases (accept, errors) store the result in the
 * context. The hierarchy is sealed: Scan, Shift, Reduce, Goto, Accept, SyntaxError, LexicalError.
 */
public sealed interface ParserPhase
        permits ScanPhase, ShiftPhase, ReducePhase, GotoPhase, AcceptPhase, SyntaxErrorPhase, LexicalErrorPhase {

    /**
     * @param context mutable parse state
     * @return the next phase
     */
    ParserPhase execute(ParseContext context);
}
