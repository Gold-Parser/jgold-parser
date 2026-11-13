package com.goldparser.engine;

import com.goldparser.model.CompiledGrammar;

/**
 * Abstract Factory for the runtime collaborators of the parser engine. Supplying a different factory swaps the
 * lexer and node creation without touching {@link LalrParser}.
 */
public interface ParserComponentFactory {

    /** @return the factory used to create tokens and reductions */
    TokenFactory createTokenFactory();

    /**
     * @param grammar compiled tables
     * @param input   text to tokenize
     * @param tokens  the token factory to use
     * @return a lexer for {@code input}
     */
    LexicalAnalysis createLexer(CompiledGrammar grammar, CharSequence input, TokenFactory tokens);
}
