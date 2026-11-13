package com.goldparser.engine;

import com.goldparser.model.CompiledGrammar;

/** The standard components: {@link DfaLexer} and {@link DefaultTokenFactory}. */
public final class DefaultParserComponentFactory implements ParserComponentFactory {
    @Override
    public TokenFactory createTokenFactory() {
        return new DefaultTokenFactory();
    }

    @Override
    public LexicalAnalysis createLexer(CompiledGrammar grammar, CharSequence input, TokenFactory tokens) {
        return new DfaLexer(grammar, input, tokens);
    }
}
