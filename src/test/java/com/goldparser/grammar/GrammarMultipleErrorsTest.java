package com.goldparser.grammar;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.MiniTest;
import java.util.List;

/** The grammar parser recovers at the next definition and reports every problem of the file. */
public final class GrammarMultipleErrorsTest {
    private GrammarMultipleErrorsTest() { }

    private static List<GrammarSyntaxException.Problem> problems(String grm) {
        try {
            new MetaLanguageParser().parse(grm);
        } catch (GrammarSyntaxException e) {
            return e.problems();
        }
        throw new AssertionError("expected a grammar error");
    }

    private static List<Integer> lines(String grm) {
        return problems(grm).stream().map(GrammarSyntaxException.Problem::line).toList();
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Grammar multiple errors");
        t.test("two bad definitions give two problems", () -> {
            eq(List.of(1, 3), lines("A = {Nope}\nB = 'b'\nC = {Missing}\n<S> ::= B"));
        });
        t.test("a bad definition does not stop later ones from being checked", () -> {
            eq(3, problems("A = {X}\nB = {Y}\n<S> ::= 'a' ?\nC = 'c'").size());
        });
        t.test("scanner and parser problems are reported together", () -> {
            eq(List.of(1, 3), lines("A = 'abc\nB = 'b'\nC = {Nope}\n<S> ::= B"));
        });
        t.test("a scanner error does not also cause a parser error on the same line", () -> {
            eq(1, problems("<S> ::= 'abc\n").size());
        });
        t.test("problems are listed in source order", () -> {
            List<Integer> lines = lines("A = {X}\nB = 'b\nC = {Y}\n<S> ::= 'a' ?");
            eq(lines.stream().sorted().toList(), lines);
        });
        t.test("the message counts the further problems", () -> {
            try {
                new MetaLanguageParser().parse("A = {X}\nB = {Y}\n<S> ::= 'a'");
                throw new AssertionError("expected failure");
            } catch (GrammarSyntaxException e) {
                check(e.getMessage().endsWith("(and 1 more)"), e.getMessage());
            }
        });
        t.test("a valid grammar still parses", () -> {
            check(new MetaLanguageParser().parse("A = 'a'\n<S> ::= A").productions().size() == 1, "one rule");
        });
        t.test("an invalid property value is reported on its own line", () -> {
            List<Integer> lines = lines("<S> ::= 'a'\n\"Case Sensitive\" = Maybe");
            eq(List.of(2), lines);
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
