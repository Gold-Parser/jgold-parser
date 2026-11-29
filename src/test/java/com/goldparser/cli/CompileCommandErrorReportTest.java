package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code compile} shows grammar errors with the offending source line underlined, as rustc does. */
public final class CompileCommandErrorReportTest {
    private CompileCommandErrorReportTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("compile: error report");
        t.test("a syntax error shows file, line, column, source line and underline", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "A = 'a'\nName = {Nope}+\n<S> ::= A\n");
            CliRun r = CliRun.run("compile", grm.toString());
            eq(1, r.code());
            eq("error: Undefined set {Nope}\n"
                    + " --> " + grm + ":2:8\n"
                    + "  |\n"
                    + "2 | Name = {Nope}+\n"
                    + "  |        ^^^^^^\n\n1 Error(s), 0 Warning(s)\n", r.err());
        });
        t.test("nothing is printed to standard output for a failed compile", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "Name = {Nope}\n<S> ::= Name\n");
            eq("", CliRun.run("compile", grm.toString()).out());
        });
        t.test("no output file is written when the grammar has errors", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "Name = {Nope}\n<S> ::= Name\n");
            CliRun.run("compile", grm.toString());
            check(!Files.exists(grm.resolveSibling("bad.cgt")), "no cgt");
        });
        t.test("a grammar problem without a position is shown as a plain error line", () -> {
            Path grm = CliRun.grammarFile("amb.grm", "\"Start Symbol\" = <E>\n<E> ::= <E> '+' <E> | n\n");
            CliRun r = CliRun.run("compile", grm.toString());
            check(r.err().startsWith("error: Shift/reduce conflict") && !r.err().contains("-->"), r.err());
        });
        t.test("a conflict is reported as an error with its details indented", () -> {
            Path grm = CliRun.grammarFile("amb.grm", "\"Start Symbol\" = <E>\n<E> ::= <E> '+' <E> | n\n");
            CliRun r = CliRun.run("compile", grm.toString());
            eq(1, r.code());
            check(r.err().startsWith("error: Shift/reduce conflict"), r.err());
            check(r.err().contains("\n  shift to state"), r.err());
        });
        t.test("a successful compile prints no diagnostics", () -> {
            Path grm = CliRun.grammarFile("ok.grm", "\"Start Symbol\" = <S>\n<S> ::= 'a'\n");
            CliRun r = CliRun.run("compile", grm.toString());
            eq(0, r.code());
            eq("", r.err());
        });
        t.test("a warning is printed as 'warning:' and does not fail the compile", () -> {
            Path grm = CliRun.grammarFile("warn.grm", "\"Strat Symbol\" = <S>\n\"Start Symbol\" = <S>\n<S> ::= 'a'\n");
            CliRun r = CliRun.run("compile", grm.toString());
            eq(0, r.code());
            check(r.err().startsWith("warning: Unrecognized parameter: 'Strat Symbol'"), r.err());
            check(r.err().endsWith("0 Error(s), 1 Warning(s)\n"), r.err());
        });
        t.test("an unreadable grammar file is a plain error", () -> {
            CliRun r = CliRun.run("compile", "/nonexistent/none.grm");
            eq(1, r.code());
            check(r.err().startsWith("error: "), r.err());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
