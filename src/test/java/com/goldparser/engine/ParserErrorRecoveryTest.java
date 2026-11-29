package com.goldparser.engine;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.model.CompiledGrammar;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;
import java.util.ArrayList;
import java.util.List;

/** After an error the parser recovers and reports further errors instead of stopping at the first. */
public final class ParserErrorRecoveryTest {
    private static final CompiledGrammar STMTS = TestGrammars.compile(TestGrammars.STATEMENTS);

    private ParserErrorRecoveryTest() { }

    private static List<ParseError> errors(String input) {
        ParseResult r = new LalrParser(STMTS).parse(input);
        check(!r.isAccepted(), "input should be rejected");
        return ((ParseResult.Rejected) r).errors();
    }

    private static List<Integer> lines(List<ParseError> errors) {
        return errors.stream().map(e -> e.position().line()).toList();
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Parser error recovery");
        t.test("valid input is still accepted", () -> {
            check(new LalrParser(STMTS).parse("a = 1;\nb = a * 2;").isAccepted(), "accepted");
        });
        t.test("two broken statements give two errors", () -> {
            eq(List.of(1, 3), lines(errors("a = ;\nb = 1;\nc = * 2;")));
        });
        t.test("errors come in input order", () -> {
            List<Integer> lines = lines(errors("a = ;\nb = 1 +;\nc = 3;\nd = * 4;"));
            eq(lines.stream().sorted().toList(), lines);
        });
        t.test("parsing resumes at the next statement after a missing operand", () -> {
            eq(2, errors("a = 1 + ;\nb = 2 + ;").size());
        });
        t.test("a stray operator is skipped and the statement is still parsed", () -> {
            eq(1, errors("a = * 2;\nb = 3;").size());
        });
        t.test("a missing operand before the semicolon does not hide the error in the next statement", () -> {
            eq(List.of(1, 2), lines(errors("a = 1 + ;\nb = * 2;")));
        });
        t.test("an unclosed parenthesis is reported once, at the semicolon", () -> {
            List<ParseError> errs = errors("a = (1 + 2;");
            eq(1, errs.size());
            eq(1, errs.get(0).position().line());
        });
        t.test("a run of garbage after one error is reported once", () -> {
            eq(1, errors("a = 1 2 3 4 5;").size());
        });
        t.test("errors right after a recovery are treated as cascades and not reported", () -> {
            eq(1, errors("a = ; ; ;\nb = 2;").size());
        });
        t.test("an error at the end of input is reported and parsing ends", () -> {
            List<ParseError> errs = errors("a = 1;\nb = ");
            eq(1, errs.size());
            eq(2, errs.get(0).position().line());
        });
        t.test("unbalanced input of only open parentheses terminates", () -> {
            check(errors("a = (((((").size() >= 1, "at least one error");
        });
        t.test("a lexical error and a syntax error are both reported", () -> {
            List<ParseError> errs = errors("a = 1 # 2;\nb = ;");
            check(errs.get(0) instanceof ParseError.LexicalError, "first is lexical");
            check(errs.get(errs.size() - 1) instanceof ParseError.SyntaxError, "last is syntax");
        });
        t.test("two lexical errors are both reported", () -> {
            eq(2, errors("a = 1 # 2;\nb = 3 $ 4;").size());
        });
        t.test("the parse listener hears about every reported error", () -> {
            List<ParseError> heard = new ArrayList<>();
            new LalrParser(STMTS).addListener(new ParseListener() {
                @Override public void syntaxError(ParseError.SyntaxError e) { heard.add(e); }
                @Override public void lexicalError(ParseError.LexicalError e) { heard.add(e); }
            }).parse("a = ;\nb = ;");
            eq(2, heard.size());
        });
        t.test("a rejected parse never yields a tree even if recovery reached the end", () -> {
            check(new LalrParser(STMTS).parse("a = 1 2;").reduction().isEmpty(), "no tree");
        });
        t.test("the first of several errors is what error() and orElseThrow report", () -> {
            ParseResult.Rejected r = (ParseResult.Rejected) new LalrParser(STMTS).parse("a = ;\nb = ;");
            eq(r.errors().get(0), r.error());
            try {
                r.orElseThrow();
                throw new AssertionError("expected ParseException");
            } catch (ParseException e) {
                eq(2, e.errors().size());
                check(e.getMessage().startsWith("1:5: "), e.getMessage());
                check(e.getMessage().endsWith("(and 1 more)"), e.getMessage());
            }
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
