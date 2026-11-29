package com.goldparser.engine;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;

/** The number of errors a parse reports can be limited, down to the old stop-at-the-first behaviour. */
public final class ParserErrorLimitTest {
    private static final CompiledGrammar STMTS = TestGrammars.compile(TestGrammars.STATEMENTS);
    private static final String THREE_BAD = "a = ;\nb = ;\nc = ;";

    private ParserErrorLimitTest() { }

    private static int count(LalrParser parser, String input) {
        return ((ParseResult.Rejected) parser.parse(input)).errors().size();
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Parser error limit");
        t.test("by default all errors of the input are reported", () -> {
            eq(3, count(new LalrParser(STMTS), THREE_BAD));
        });
        t.test("maxErrors(1) stops at the first error", () -> {
            eq(1, count(new LalrParser(STMTS).maxErrors(1), THREE_BAD));
        });
        t.test("maxErrors(2) stops after two errors", () -> {
            eq(2, count(new LalrParser(STMTS).maxErrors(2), THREE_BAD));
        });
        t.test("a limit above the number of errors changes nothing", () -> {
            eq(3, count(new LalrParser(STMTS).maxErrors(50), THREE_BAD));
        });
        t.test("the limit also stops after a lexical error", () -> {
            eq(1, count(new LalrParser(STMTS).maxErrors(1), "a = 1 # 2; b = ;"));
        });
        t.test("a limit below one is refused", () -> {
            try {
                new LalrParser(STMTS).maxErrors(0);
                throw new AssertionError("expected IllegalArgumentException");
            } catch (IllegalArgumentException e) {
                check(e.getMessage().contains("at least 1"), e.getMessage());
            }
        });
        t.test("the limit does not affect valid input", () -> {
            check(new LalrParser(STMTS).maxErrors(1).parse("a = 1;").isAccepted(), "accepted");
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
