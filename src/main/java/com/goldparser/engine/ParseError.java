package com.goldparser.engine;

import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Why (part of) a parse failed. */
public sealed interface ParseError {

    /** @return where the problem starts (inclusive) */
    Position position();

    /** @return where the problem ends (exclusive) */
    Position end();

    /** @return a readable message; it does not include the position, which {@link #position()} carries */
    String message();

    /**
     * The lexer could not recognise the input (or a group was left unterminated).
     *
     * @param token a token of the Error symbol holding the offending text
     */
    record LexicalError(Token token) implements ParseError {
        @Override public Position position() { return token.position(); }
        @Override public Position end() { return token.end(); }
        @Override public String message() {
            return "Unexpected input: '" + shorten(token.text()) + "'";
        }
    }

    /**
     * The token is not acceptable in the current parser state.
     *
     * @param found    the offending token (EOF included)
     * @param expected every terminal the parser table would have accepted here, without duplicates and sorted by
     *                 display name
     * @param previous the token consumed just before {@code found}, or {@code null} at the start of the input
     */
    record SyntaxError(Token found, List<Symbol> expected, Token previous) implements ParseError {
        public SyntaxError {
            expected = expected.stream().distinct().sorted(Comparator.comparing(Symbol::displayName)).toList();
        }

        /**
         * @param found    the offending token
         * @param expected the acceptable terminals
         */
        public SyntaxError(Token found, List<Symbol> expected) {
            this(found, expected, null);
        }

        @Override public Position position() { return found.position(); }
        @Override public Position end() { return found.end(); }

        /** @return {@code true} if the offending token is the end of the input */
        public boolean atEndOfInput() {
            return found.symbol().kind() == SymbolKind.END_OF_FILE;
        }

        /** @return the expected terminals as display strings, e.g. {@code '('}, {@code Number} */
        public List<String> expectedNames() {
            return expected.stream().map(Symbol::displayName).toList();
        }

        @Override public String message() {
            String what = atEndOfInput()
                    ? "Unexpected " + found.symbol().name()
                    : "Unexpected " + found.symbol().name() + ": '" + shorten(found.text()) + "'";
            return expected.isEmpty() ? what + "."
                    : what + ". Expected: " + expectedNames().stream().collect(Collectors.joining(", ")) + ".";
        }
    }

    private static String shorten(String text) {
        String shown = text.length() > 20 ? text.substring(0, 20) + "..." : text;
        return shown.replace("\n", "\\n").replace("\r", "\\r");
    }
}
