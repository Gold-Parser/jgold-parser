package com.goldparser.engine;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;
import java.util.List;

/** A syntax error lists every terminal the parser table would have accepted. */
public final class ExpectedTerminalsMessageTest {
    private static final CompiledGrammar CALC = TestGrammars.compile(TestGrammars.CALC);

    private ExpectedTerminalsMessageTest() { }

    private static ParseError.SyntaxError firstSyntaxError(String input) {
        ParseResult r = new LalrParser(CALC).parse(input);
        return (ParseError.SyntaxError) ((ParseResult.Rejected) r).error();
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Expected terminals in syntax errors");
        t.test("the message names the symbol, the text and every expected terminal", () -> {
            eq("Unexpected /: '/'. Expected: '(', '-', Number.", firstSyntaxError("/ 1").message());
        });
        t.test("a name-only terminal is shown without quotes", () -> {
            check(firstSyntaxError("/ 1").message().endsWith("Number."), firstSyntaxError("/ 1").message());
        });
        t.test("the message at the end of input says EOF", () -> {
            eq("Unexpected EOF. Expected: '(', '-', Number.", firstSyntaxError("1 +").message());
        });
        t.test("end of input is among the expected terminals after a complete expression", () -> {
            ParseError.SyntaxError e = firstSyntaxError("1 2");
            check(e.expectedNames().contains("EOF"), e.message());
        });
        t.test("expected holds exactly the terminal entries of the table state", () -> {
            ParseError.SyntaxError e = firstSyntaxError("(1 + )");
            eq(List.of("'('", "'-'", "Number"), e.expectedNames());
        });
        t.test("expected terminals are sorted and contain no duplicates", () -> {
            List<String> names = firstSyntaxError("1 2").expectedNames();
            eq(names.stream().distinct().sorted().toList(), names);
        });
        t.test("the error position is that of the offending token", () -> {
            ParseError.SyntaxError e = firstSyntaxError("1 +\n  * 2");
            eq(2, e.position().line());
            eq(3, e.position().column());
        });
        t.test("the error ends after the offending token", () -> {
            ParseError.SyntaxError e = firstSyntaxError("1 +\n  * 2");
            eq(4, e.end().column());
        });
        t.test("a lexical error message names the unrecognised text", () -> {
            ParseResult r = new LalrParser(CALC).parse("1 # 2");
            eq("Unexpected input: '#'", ((ParseResult.Rejected) r).error().message());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
