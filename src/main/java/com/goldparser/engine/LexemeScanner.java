package com.goldparser.engine;

import com.goldparser.model.CompiledGrammar;
import java.util.ArrayList;
import java.util.List;

/** Runs the lexer alone over a text and returns everything it found, including whitespace and comments. */
public final class LexemeScanner {
    private LexemeScanner() { }

    /**
     * @param grammar the compiled tables
     * @param input   the text to tokenize
     * @return all lexemes in input order, ending with the end-of-input marker
     */
    public static List<Lexeme> scan(CompiledGrammar grammar, CharSequence input) {
        List<Lexeme> lexemes = new ArrayList<>();
        DfaLexer lexer = new DfaLexer(grammar, input, new DefaultTokenFactory()).onLexeme(lexemes::add);
        Lexeme last;
        do {
            last = Lexeme.of(lexer.nextToken());
            lexemes.add(last);
        } while (!last.isEndOfFile());
        return lexemes;
    }
}
