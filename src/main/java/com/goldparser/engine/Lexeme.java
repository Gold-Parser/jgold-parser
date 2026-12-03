package com.goldparser.engine;

import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.Optional;

/**
 * One piece of the input as the lexer sees it, whether or not the parser gets to see it: a token, a run of noise
 * such as whitespace, or a part of a lexical group such as a comment.
 *
 * @param symbol the symbol the lexer assigned to the text
 * @param text   the text
 * @param start  start position (inclusive)
 * @param end    end position (exclusive)
 * @param group  the lexical group the text lies in, if any
 */
public record Lexeme(Symbol symbol, String text, Position start, Position end, Optional<LexicalGroup> group) {

    /** @return a lexeme for a token the lexer handed to the parser */
    public static Lexeme of(Token token) {
        return new Lexeme(token.symbol(), token.text(), token.position(), token.end(), Optional.empty());
    }

    /** @return whether the parser sees this lexeme: not noise and not inside a group such as a comment */
    public boolean significant() {
        return group.isEmpty() && symbol.kind() != SymbolKind.NOISE;
    }

    /** @return whether the lexer could not tokenize this text */
    public boolean isError() {
        return symbol.kind() == SymbolKind.ERROR;
    }

    /** @return whether this is the end-of-input marker */
    public boolean isEndOfFile() {
        return symbol.kind() == SymbolKind.END_OF_FILE;
    }
}
