package com.goldparser.diagnostic;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.engine.LalrParser;
import com.goldparser.engine.Position;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;
import java.util.List;

/** Text rendering of diagnostics with source snippets. */
public final class TextDiagnosticRendererTest {
    private TextDiagnosticRendererTest() { }

    private static Position at(int offset, int line, int column) {
        return new Position(offset, line, column);
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Text diagnostic renderer");
        t.test("renders header, location, source line and underline", () -> {
            Diagnostic d = Diagnostic.error("Unexpected /: '/'. Expected: '(', '-', Number.", at(2, 1, 3), at(3, 1, 4),
                    List.of());
            eq("""
                    error: Unexpected /: '/'. Expected: '(', '-', Number.
                     --> calc.txt:1:3
                      |
                    1 | 1 / 2
                      |   ^
                    """, new TextDiagnosticRenderer("calc.txt", "1 / 2").render(d));
        });
        t.test("a label's text follows the underline", () -> {
            Diagnostic d = Diagnostic.error("bad", at(2, 1, 3), at(5, 1, 6), List.of())
                    .withLabels(List.of(Label.primary(at(2, 1, 3), at(5, 1, 6), "here")));
            check(new TextDiagnosticRenderer("f", "ab cde").render(d).contains("  |   ^^^ here\n"), "marker row");
        });
        t.test("a missing-token diagnostic is drawn like rustc does", () -> {
            String padded = "    let f = Foo { x: y }\n\n    println!(\"{}\", f.x);\n";
            Diagnostic d = Diagnostic.error("expected `;`, found `println`", at(24, 1, 25), at(24, 1, 25),
                    List.of()).withLabels(List.of(
                    Label.primary(at(24, 1, 25), at(24, 1, 25), "help: add `;` here"),
                    Label.secondary(at(30, 3, 5), at(37, 3, 12), "unexpected token")));
            eq("""
                    error: expected `;`, found `println`
                     --> src/main.rs:1:25
                      |
                    1 |     let f = Foo { x: y }
                      |                         ^ help: add `;` here
                    2 |
                    3 |     println!("{}", f.x);
                      |     ------- unexpected token
                    """, new TextDiagnosticRenderer("src/main.rs", padded).render(d));
        });
        t.test("one blank line between two labelled lines is shown, a longer gap becomes dots", () -> {
            String src = "a\nb\nc\nd\ne\n";
            Diagnostic near = Diagnostic.error("x", at(0, 1, 1), at(1, 1, 2), List.of()).withLabels(List.of(
                    Label.primary(at(0, 1, 1), at(1, 1, 2), ""), Label.secondary(at(4, 3, 1), at(5, 3, 2), "")));
            check(new TextDiagnosticRenderer("f", src).render(near).contains("2 | b\n"), "line 2 shown");
            Diagnostic far = Diagnostic.error("x", at(0, 1, 1), at(1, 1, 2), List.of()).withLabels(List.of(
                    Label.primary(at(0, 1, 1), at(1, 1, 2), ""), Label.secondary(at(8, 5, 1), at(9, 5, 2), "")));
            String out = new TextDiagnosticRenderer("f", src).render(far);
            check(out.contains("...\n") && !out.contains("3 | c"), out);
        });
        t.test("line numbers are right-aligned to the widest one", () -> {
            StringBuilder src = new StringBuilder();
            for (int i = 1; i <= 12; i++) {
                src.append("l").append(i).append('\n');
            }
            Diagnostic d = Diagnostic.error("x", at(0, 9, 1), at(1, 9, 2), List.of()).withLabels(List.of(
                    Label.primary(at(0, 9, 1), at(1, 9, 2), ""), Label.secondary(at(0, 12, 1), at(1, 12, 2), "")));
            String out = new TextDiagnosticRenderer("f", src).render(d);
            check(out.contains(" 9 | l9\n") && out.contains("12 | l12\n"), out);
        });
        t.test("a diagnostic without location is a single message line", () -> {
            eq("error: no rules\n", new TextDiagnosticRenderer("f", "").render(Diagnostic.error("no rules")));
        });
        t.test("a warning is introduced with 'warning:'", () -> {
            eq("warning: careful\n", new TextDiagnosticRenderer("f", "").render(Diagnostic.warning("careful")));
        });
        t.test("further message lines of a location-less diagnostic are indented", () -> {
            eq("error: conflict\n  shift to 3\n",
                    new TextDiagnosticRenderer("f", "").render(Diagnostic.error("conflict\nshift to 3")));
        });
        t.test("tabs in the source line are expanded and the underline stays aligned", () -> {
            Diagnostic d = Diagnostic.error("x", at(1, 1, 2), at(2, 1, 3), List.of());
            check(new TextDiagnosticRenderer("f", "\tx").render(d).contains("1 |     x\n  |     ^\n"),
                    new TextDiagnosticRenderer("f", "\tx").render(d));
        });
        t.test("an underline for a span ending on a later line stops at the end of the first line", () -> {
            Diagnostic d = Diagnostic.error("x", at(1, 1, 2), at(6, 2, 3), List.of());
            check(new TextDiagnosticRenderer("f", "a\"bc\nde\"").render(d).contains("  |  ^^^\n"),
                    new TextDiagnosticRenderer("f", "a\"bc\nde\"").render(d));
        });
        t.test("the output ends with the number of errors and warnings", () -> {
            String out = new TextDiagnosticRenderer("f", "").render(
                    List.of(Diagnostic.error("a"), Diagnostic.warning("w"), Diagnostic.error("b")));
            eq("error: a\n\nwarning: w\n\nerror: b\n\n2 Error(s), 1 Warning(s)\n", out);
        });
        t.test("a single error is followed by its count line", () -> {
            eq("error: a\n\n1 Error(s), 0 Warning(s)\n",
                    new TextDiagnosticRenderer("f", "").render(List.of(Diagnostic.error("a"))));
        });
        t.test("no diagnostics render as nothing", () -> {
            eq("", new TextDiagnosticRenderer("f", "").render(List.of()));
        });
        t.test("a real parse error renders with its expected terminals", () -> {
            var g = TestGrammars.compile(TestGrammars.CALC);
            var d = ParseDiagnostics.of(new LalrParser(g).parse("/ 2")).get(0);
            check(new TextDiagnosticRenderer("in", "/ 2").render(d)
                    .startsWith("error: Unexpected /: '/'. Expected: '(', '-', Number.\n --> in:1:1\n"), "header");
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
