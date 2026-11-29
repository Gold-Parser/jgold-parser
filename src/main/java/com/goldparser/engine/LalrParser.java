package com.goldparser.engine;

import com.goldparser.engine.state.ParseContext;
import com.goldparser.engine.state.ParserPhase;
import com.goldparser.engine.state.ScanPhase;
import com.goldparser.model.CompiledGrammar;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The LALR(1) parser engine. It is driven entirely by a {@link CompiledGrammar} and obtains its lexer and
 * node factory from a {@link ParserComponentFactory}, so it knows no concrete lexer or table producer.
 * Instances are reusable and thread-safe as long as the registered listeners are.
 */
public final class LalrParser {
    private final CompiledGrammar grammar;
    private final ParserComponentFactory components;
    private final List<ParseListener> listeners = new ArrayList<>();
    private final List<SemanticActionListener> semanticListeners = new ArrayList<>();
    private int maxErrors = DEFAULT_MAX_ERRORS;

    /** Default limit of reported errors per parse. */
    public static final int DEFAULT_MAX_ERRORS = 100;

    /** @param grammar the compiled grammar */
    public LalrParser(CompiledGrammar grammar) {
        this(grammar, new DefaultParserComponentFactory());
    }

    /**
     * @param grammar    the compiled grammar
     * @param components factory of lexer and nodes
     */
    public LalrParser(CompiledGrammar grammar, ParserComponentFactory components) {
        this.grammar = Objects.requireNonNull(grammar);
        this.components = Objects.requireNonNull(components);
    }

    /** Registers a progress observer. @return this parser */
    public LalrParser addListener(ParseListener listener) {
        listeners.add(Objects.requireNonNull(listener));
        return this;
    }

    /** Registers a semantic action hook. @return this parser */
    public LalrParser addSemanticListener(SemanticActionListener listener) {
        semanticListeners.add(Objects.requireNonNull(listener));
        return this;
    }

    /**
     * Sets how many errors a parse reports before it gives up. After an error the parser recovers and goes on to
     * find further ones; {@code 1} restores stop-at-the-first-error behaviour.
     *
     * @param limit the maximum number of errors, at least 1 (default {@value #DEFAULT_MAX_ERRORS})
     * @return this parser
     */
    public LalrParser maxErrors(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("maxErrors must be at least 1");
        }
        this.maxErrors = limit;
        return this;
    }

    /**
     * Parses {@code input}.
     *
     * @param input the text
     * @return {@link ParseResult.Accepted} with the reduction tree, or {@link ParseResult.Rejected} with every error found
     */
    public ParseResult parse(CharSequence input) {
        TokenFactory tokens = components.createTokenFactory();
        LexicalAnalysis lexer = components.createLexer(grammar, input, tokens);
        List<SemanticActionListener> sem = List.copyOf(semanticListeners);
        ParseContext ctx = new ParseContext(grammar, lexer, tokens, ParseListener.composite(listeners),
                r -> sem.forEach(s -> s.onReduction(r)), maxErrors);
        ParserPhase phase = ScanPhase.INSTANCE;
        while (ctx.result() == null) {
            phase = phase.execute(ctx);
        }
        return ctx.result();
    }
}
