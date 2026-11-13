package com.goldparser.engine;

import com.goldparser.model.Symbol;
import java.util.List;
import java.util.stream.Collectors;

/** Why a parse failed. */
public sealed interface ParseError {

    /** @return where the problem was detected */
    Position position();

    /** @return a readable message */
    String message();

    /**
     * The lexer could not recognise the input (or a group was left unterminated).
     *
     * @param token a token of the Error symbol holding the offending text
     */
    record LexicalError(Token token) implements ParseError {
        @Override public Position position() { return token.position(); }
        @Override public String message() {
            String shown = token.text().length() > 20 ? token.text().substring(0, 20) + "..." : token.text();
            return "Lexical error at " + position() + ": unexpected '" + shown.replace("\n", "\\n") + "'";
        }
    }

    /**
     * The token is not acceptable in the current parser state.
     *
     * @param found    the offending token (EOF included)
     * @param expected terminals that would have been acceptable
     */
    record SyntaxError(Token found, List<Symbol> expected) implements ParseError {
        public SyntaxError { expected = List.copyOf(expected); }
        @Override public Position position() { return found.position(); }
        @Override public String message() {
            String what = found.symbol().kind() == com.goldparser.model.SymbolKind.END_OF_FILE
                    ? "end of input" : "'" + found.text() + "'";
            return "Syntax error at " + position() + ": unexpected " + what + "; expected one of: "
                    + expected.stream().map(Symbol::displayName).collect(Collectors.joining(", "));
        }
    }
}
