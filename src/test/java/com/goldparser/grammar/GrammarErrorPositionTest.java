package com.goldparser.grammar;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.MiniTest;

/** Grammar (.grm) errors know their line, column, end and absolute offset. */
public final class GrammarErrorPositionTest {
    private GrammarErrorPositionTest() { }

    private static GrammarSyntaxException.Problem problem(String grm) {
        try {
            new MetaLanguageParser().parse(grm);
        } catch (GrammarSyntaxException e) {
            return e.problems().get(0);
        }
        throw new AssertionError("expected a grammar error");
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Grammar error positions");
        t.test("an undefined set is reported at the set reference", () -> {
            GrammarSyntaxException.Problem p = problem("Name = {Nope}+\n<S> ::= Name");
            eq("Undefined set {Nope}", p.message());
            eq(1, p.start().line());
            eq(8, p.start().column());
            eq(14, p.end().column());
        });
        t.test("the offset is absolute, counted from the start of the file", () -> {
            GrammarSyntaxException.Problem p = problem("Ok = 'a'\nName = {Nope}+\n<S> ::= Ok");
            eq(2, p.start().line());
            eq(16, p.start().offset());
            eq(22, p.end().offset());
        });
        t.test("an unterminated literal spans the rest of its line", () -> {
            GrammarSyntaxException.Problem p = problem("Str = 'abc\n<S> ::= Str");
            eq("Unterminated literal", p.message());
            eq(7, p.start().column());
            eq(11, p.end().column());
        });
        t.test("an unterminated block comment is reported at its opening", () -> {
            GrammarSyntaxException.Problem p = problem("A = 'a'\n  !* never closed\n<S> ::= A");
            eq("Unterminated block comment", p.message());
            eq(2, p.start().line());
            eq(3, p.start().column());
            eq(5, p.end().column());
        });
        t.test("an unexpected token in a rule is reported at that token", () -> {
            GrammarSyntaxException.Problem p = problem("A = 'a'\n<S> ::= A ? A");
            eq(2, p.start().line());
            eq(11, p.start().column());
        });
        t.test("a group start without end is reported at the start definition", () -> {
            GrammarSyntaxException.Problem p = problem("Comment Start = '/*'\n<S> ::= 'a'");
            check(p.message().contains("Comment Start"), p.message());
            eq(1, p.start().line());
            eq(1, p.start().column());
        });
        t.test("an invalid attribute is reported at its definition", () -> {
            GrammarSyntaxException.Problem p = problem("A = 'a'\nA @= { Type = Weird }\n<S> ::= A");
            eq(2, p.start().line());
            check(p.message().contains("Type must be"), p.message());
        });
        t.test("line() of the exception is the line of the first problem", () -> {
            try {
                new MetaLanguageParser().parse("A = 'a'\nB = {Nope}\n<S> ::= A");
                throw new AssertionError("expected failure");
            } catch (GrammarSyntaxException e) {
                eq(2, e.line());
                check(e.getMessage().startsWith("line 2: "), e.getMessage());
            }
        });
        t.test("positions after a block comment keep correct lines and columns", () -> {
            GrammarSyntaxException.Problem p = problem("!* one\ntwo *!\nName = {Nope}\n<S> ::= Name");
            eq(3, p.start().line());
            eq(8, p.start().column());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
