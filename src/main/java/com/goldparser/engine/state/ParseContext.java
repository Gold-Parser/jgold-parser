package com.goldparser.engine.state;

import com.goldparser.engine.LexicalAnalysis;
import com.goldparser.engine.ParseError;
import com.goldparser.engine.ParseListener;
import com.goldparser.engine.ParseNode;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.SemanticActionListener;
import com.goldparser.engine.Token;
import com.goldparser.engine.TokenFactory;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.LalrAction;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Mutable working state shared by the {@link ParserPhase}s of one parse. */
public final class ParseContext {

    /**
     * One stack slot.
     *
     * @param state LALR state
     * @param node  the shifted token or built reduction ({@code null} for the bottom slot)
     */
    public record StackEntry(int state, ParseNode node) { }

    private final CompiledGrammar grammar;
    private final LexicalAnalysis lexer;
    private final TokenFactory factory;
    private final ParseListener listener;
    private final SemanticActionListener semantic;
    private final Deque<StackEntry> stack = new ArrayDeque<>();
    private final List<ParseError> errors = new ArrayList<>();
    private final int maxErrors;
    private int suppressed;
    private boolean recovering;
    private Token lookahead;
    private Token previous;
    private ParseResult result;

    /** Shifts that must succeed after an error before the next syntax error is reported (avoids cascades). */
    public static final int SUPPRESSION_SHIFTS = 2;

    /**
     * @param grammar  compiled tables
     * @param lexer    token source
     * @param factory  node factory
     * @param listener progress observer
     * @param semantic semantic action hook
     */
    public ParseContext(CompiledGrammar grammar, LexicalAnalysis lexer, TokenFactory factory,
                        ParseListener listener, SemanticActionListener semantic) {
        this(grammar, lexer, factory, listener, semantic, Integer.MAX_VALUE);
    }

    /**
     * @param grammar   compiled tables
     * @param lexer     token source
     * @param factory   node factory
     * @param listener  progress observer
     * @param semantic  semantic action hook
     * @param maxErrors the parse stops once this many errors were reported ({@code 1}: stop at the first)
     */
    public ParseContext(CompiledGrammar grammar, LexicalAnalysis lexer, TokenFactory factory,
                        ParseListener listener, SemanticActionListener semantic, int maxErrors) {
        this.maxErrors = maxErrors;
        this.grammar = grammar;
        this.lexer = lexer;
        this.factory = factory;
        this.listener = listener;
        this.semantic = semantic;
        stack.push(new StackEntry(grammar.initialLalrState(), null));
    }

    public CompiledGrammar grammar() { return grammar; }
    public TokenFactory factory() { return factory; }
    public ParseListener listener() { return listener; }
    public SemanticActionListener semantic() { return semantic; }

    /** @return the LALR state on top of the stack */
    public int currentState() {
        return stack.peek().state();
    }

    /** @return the top stack entry */
    public StackEntry top() {
        return stack.peek();
    }

    void push(StackEntry e) {
        stack.push(e);
    }

    StackEntry pop() {
        return stack.pop();
    }

    /** @return the lookahead token, reading it from the lexer on first use */
    Token lookahead() {
        if (lookahead == null) {
            lookahead = lexer.nextToken();
            listener.tokenRead(lookahead);
        }
        return lookahead;
    }

    void consumeLookahead() {
        previous = lookahead;
        lookahead = null;
    }

    /** @return the token consumed (shifted or skipped) most recently, or {@code null} */
    Token previousToken() {
        return previous;
    }

    // ----- error bookkeeping ----------------------------------------------------------------------------

    /** @return the errors reported so far */
    public List<ParseError> errors() {
        return errors;
    }

    boolean hasErrors() {
        return !errors.isEmpty();
    }

    boolean limitReached() {
        return errors.size() >= maxErrors;
    }

    /** @return {@code true} while a recent error makes follow-up syntax errors likely to be mere cascades */
    boolean suppressing() {
        return suppressed > 0;
    }

    /** Starts (or restarts) the cascade suppression window. */
    void armSuppression() {
        suppressed = SUPPRESSION_SHIFTS;
    }

    /** @return {@code true} from a syntax error until recovery has found a place to resume */
    boolean recovering() {
        return recovering;
    }

    void setRecovering(boolean value) {
        recovering = value;
    }

    /** @return {@code true} if the current state has an action for {@code token} */
    boolean canAct(Token token) {
        return grammar.lalrState(currentState()).actionFor(token.symbol().index())
                .filter(a -> !(a instanceof LalrAction.Goto)).isPresent();
    }

    void tokenShifted() {
        if (suppressed > 0) {
            suppressed--;
        }
    }

    void report(ParseError error) {
        errors.add(error);
    }

    /** Ends the parse with every error reported so far. */
    void reject() {
        finish(new ParseResult.Rejected(errors));
    }

    /**
     * Finds the nearest stack entry below the top whose state can shift {@code token}.
     *
     * @return how many entries to pop to reach it, or {@code -1} if no state can
     */
    int resynchronisationDepth(Token token) {
        int depth = 0;
        for (StackEntry entry : stack) {
            if (depth > 0 && grammar.lalrState(entry.state()).actionFor(token.symbol().index())
                    .orElse(null) instanceof LalrAction.Shift) {
                return depth;
            }
            depth++;
        }
        return -1;
    }

    void finish(ParseResult r) {
        this.result = r;
    }

    /** @return the final result, or {@code null} while parsing continues */
    public ParseResult result() {
        return result;
    }
}
