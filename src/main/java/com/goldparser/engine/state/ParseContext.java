package com.goldparser.engine.state;

import com.goldparser.engine.LexicalAnalysis;
import com.goldparser.engine.ParseListener;
import com.goldparser.engine.ParseNode;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.SemanticActionListener;
import com.goldparser.engine.Token;
import com.goldparser.engine.TokenFactory;
import com.goldparser.model.CompiledGrammar;
import java.util.ArrayDeque;
import java.util.Deque;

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
    private Token lookahead;
    private ParseResult result;

    /**
     * @param grammar  compiled tables
     * @param lexer    token source
     * @param factory  node factory
     * @param listener progress observer
     * @param semantic semantic action hook
     */
    public ParseContext(CompiledGrammar grammar, LexicalAnalysis lexer, TokenFactory factory,
                        ParseListener listener, SemanticActionListener semantic) {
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
        lookahead = null;
    }

    void finish(ParseResult r) {
        this.result = r;
    }

    /** @return the final result, or {@code null} while parsing continues */
    public ParseResult result() {
        return result;
    }
}
