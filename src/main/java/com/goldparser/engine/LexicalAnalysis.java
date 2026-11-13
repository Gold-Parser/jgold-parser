package com.goldparser.engine;

/** The only thing the parser engine needs from a lexer (Interface Segregation / Dependency Inversion). */
public interface LexicalAnalysis {

    /**
     * Produces the next significant token. Noise (whitespace, comments) is skipped. At the end of input an
     * EOF token is returned (repeatedly); unrecognised input yields a token of the Error symbol.
     *
     * @return the next token, never {@code null}
     */
    Token nextToken();
}
