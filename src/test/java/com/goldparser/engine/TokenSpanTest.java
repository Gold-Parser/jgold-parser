package com.goldparser.engine;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.SymbolKind;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;
import java.util.ArrayList;
import java.util.List;

/** Tokens carry start and end (line, column, absolute offset). */
public final class TokenSpanTest {
    private static final CompiledGrammar TEXT = TestGrammars.compile(TestGrammars.TEXT);

    private TokenSpanTest() { }

    private static List<Token> lex(CompiledGrammar g, String input) {
        DfaLexer lexer = new DfaLexer(g, input, new DefaultTokenFactory());
        List<Token> out = new ArrayList<>();
        Token t;
        do {
            t = lexer.nextToken();
            out.add(t);
        } while (t.symbol().kind() != SymbolKind.END_OF_FILE);
        return out;
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Token spans");
        t.test("a token ends in the column after its last character", () -> {
            Token word = lex(TEXT, "hello").get(0);
            eq(1, word.position().column());
            eq(6, word.end().column());
            eq(1, word.end().line());
        });
        t.test("start and end carry absolute character offsets", () -> {
            Token second = lex(TEXT, "ab cde").get(1);
            eq(3, second.position().offset());
            eq(6, second.end().offset());
        });
        t.test("length is the distance between the two offsets", () -> {
            eq(3, lex(TEXT, "ab cde").get(1).length());
        });
        t.test("offsets keep counting across lines", () -> {
            Token onLine3 = lex(TEXT, "a\nb\ncc").get(2);
            eq(4, onLine3.position().offset());
            eq(3, onLine3.position().line());
            eq(6, onLine3.end().offset());
        });
        t.test("a token spanning lines ends on a later line", () -> {
            Token text = lex(TEXT, "\"ab\ncd\"").get(0);
            eq(1, text.position().line());
            eq(2, text.end().line());
            eq(4, text.end().column());
        });
        t.test("a CRLF counts as one line break in end positions", () -> {
            Token text = lex(TEXT, "\"ab\r\ncd\"").get(0);
            eq(2, text.end().line());
            eq(4, text.end().column());
            eq(8, text.end().offset());
        });
        t.test("the EOF token is empty and sits at the end of the input", () -> {
            List<Token> tokens = lex(TEXT, "ab\n");
            Token eof = tokens.get(tokens.size() - 1);
            eq(eof.position(), eof.end());
            eq(3, eof.position().offset());
            eq(2, eof.position().line());
            eq(0, eof.length());
        });
        t.test("an unrecognised character has a one-character span", () -> {
            Token bad = lex(TEXT, "ab #").get(1);
            eq(SymbolKind.ERROR, bad.symbol().kind());
            eq(3, bad.position().offset());
            eq(4, bad.end().offset());
        });
        t.test("a reduction spans from its first child's start to its last child's end", () -> {
            Reduction root = new LalrParser(TEXT).parse("ab  cd").orElseThrow();
            eq(0, root.position().offset());
            eq(6, root.end().offset());
        });
        t.test("an empty reduction has an empty span", () -> {
            CompiledGrammar g = TestGrammars.compile(TestGrammars.NULLABLE);
            Reduction root = new LalrParser(g).parse("").orElseThrow();
            eq(root.position(), root.end());
        });
        t.test("a token's end never precedes its start", () -> {
            for (Token tok : lex(TEXT, "a \"b\nc\" dd")) {
                check(tok.end().offset() >= tok.position().offset(), tok.text());
            }
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
