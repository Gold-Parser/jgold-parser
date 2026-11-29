package com.goldparser.diagnostic;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.engine.LalrParser;
import com.goldparser.engine.ParseResult;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;
import java.util.List;

/** Parse errors become Diagnostic objects. */
public final class ParseDiagnosticsTest {
    private static final CompiledGrammar CALC = TestGrammars.compile(TestGrammars.CALC);
    private static final CompiledGrammar ASSIGN = TestGrammars.compile(TestGrammars.ASSIGNMENT);

    private ParseDiagnosticsTest() { }

    private static List<Diagnostic> diagnose(CompiledGrammar g, String input) {
        return ParseDiagnostics.of(new LalrParser(g).parse(input));
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Parse errors as diagnostics");
        t.test("an accepted parse has no diagnostics", () -> {
            check(diagnose(CALC, "1 + 2").isEmpty(), "none");
        });
        t.test("a syntax error carries message, position and expected list", () -> {
            Diagnostic d = diagnose(CALC, "1 + / 2").get(0);
            eq("Unexpected /: '/'. Expected: '(', '-', Number.", d.message());
            eq(5, d.position().column());
            eq(6, d.end().column());
            eq(List.of("'('", "'-'", "Number"), d.expected());
            eq(Severity.ERROR, d.severity());
        });
        t.test("there is one diagnostic per reported error", () -> {
            CompiledGrammar stmts = TestGrammars.compile(TestGrammars.STATEMENTS);
            eq(2, diagnose(stmts, "a = ;\nb = ;").size());
        });
        t.test("a lexical error has no expected list and a primary label", () -> {
            Diagnostic d = diagnose(CALC, "1 # 2").get(0);
            eq("Unexpected input: '#'", d.message());
            check(d.expected().isEmpty(), "no expected");
            check(d.labels().get(0).primary(), "primary label");
        });
        t.test("the label of a syntax error names what was expected", () -> {
            eq("expected '(', '-' or Number", diagnose(CALC, "1 + / 2").get(0).labels().get(0).text());
        });
        t.test("a missing token at a line end gets an add-it-here label after the previous token", () -> {
            Diagnostic d = diagnose(ASSIGN, "x = 5\ny").get(0);
            Label help = d.labels().get(0);
            check(help.primary(), "help label is primary");
            eq("help: add `;` here", help.text());
            eq(1, help.start().line());
            eq(6, help.start().column());
            eq(help.start(), help.end());
        });
        t.test("that case also marks the unexpected token as secondary", () -> {
            Label other = diagnose(ASSIGN, "x = 5\ny").get(0).labels().get(1);
            check(!other.primary(), "secondary");
            eq("unexpected token", other.text());
            eq(2, other.start().line());
        });
        t.test("on the same line the unexpected token itself is underlined", () -> {
            Diagnostic d = diagnose(ASSIGN, "x = 5 y").get(0);
            eq(1, d.labels().size());
            eq("expected ;", d.labels().get(0).text().replace("'", ""));
        });
        t.test("a diagnostic for end of input says so in its secondary label", () -> {
            Diagnostic d = diagnose(ASSIGN, "x = 5\n").get(0);
            eq("unexpected end of input", d.labels().get(1).text());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
