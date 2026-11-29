package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Path;

/** {@code compile --json-diagnostics} reports problems as JSON for IDEs. */
public final class CompileCommandJsonDiagnosticsTest {
    private CompileCommandJsonDiagnosticsTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("compile: --json-diagnostics");
        t.test("an error is one line of JSON on standard error", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "A = 'a'\nName = {Nope}+\n<S> ::= A\n");
            CliRun r = CliRun.run("compile", grm.toString(), "--json-diagnostics");
            eq(1, r.code());
            check(r.err().contains("\"file\":"), r.err());
            check(r.err().contains("\"severity\":\"error\""), r.err());
            check(r.err().contains("\"message\":\"Undefined set {Nope}\""), r.err());
            check(r.err().contains("\"position\":{\"line\":2,\"column\":8,\"offset\":15}"), r.err());
            check(r.err().contains("\"end\":{\"line\":2,\"column\":14,\"offset\":21}"), r.err());
            check(r.err().contains("\"expected\":[]"), r.err());
            check(r.err().contains("\"labels\":[]"), r.err());
        });
        t.test("no text rendering appears in JSON mode", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "Name = {Nope}\n<S> ::= Name\n");
            String err = CliRun.run("compile", grm.toString(), "--json-diagnostics").err();
            check(!err.contains("-->") && err.startsWith("{"), err);
        });
        t.test("standard output stays empty on failure", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "Name = {Nope}\n<S> ::= Name\n");
            eq("", CliRun.run("compile", grm.toString(), "--json-diagnostics").out());
        });
        t.test("several errors are several entries of one JSON document", () -> {
            Path grm = CliRun.grammarFile("two.grm", "A = {X}\nB = {Y}\n<S> ::= 'a'\n");
            String err = CliRun.run("compile", grm.toString(), "--json-diagnostics").err();
            eq(1, err.split("\n").length);
            check(err.contains("},{\"severity\""), err);
        });
        t.test("compile problems without a location have a null position", () -> {
            Path grm = CliRun.grammarFile("amb.grm", "\"Start Symbol\" = <E>\n<E> ::= <E> '+' <E> | n\n");
            String err = CliRun.run("compile", grm.toString(), "--json-diagnostics").err();
            check(err.contains("\"position\":null"), err);
        });
        t.test("a warning is reported as JSON and the compile still succeeds", () -> {
            Path grm = CliRun.grammarFile("warn.grm", "\"Strat Symbol\" = <S>\n\"Start Symbol\" = <S>\n<S> ::= 'a'\n");
            CliRun r = CliRun.run("compile", grm.toString(), "--json-diagnostics");
            eq(0, r.code());
            check(r.err().contains("\"severity\":\"warning\""), r.err());
        });
        t.test("a clean compile prints no JSON", () -> {
            Path grm = CliRun.grammarFile("ok.grm", "\"Start Symbol\" = <S>\n<S> ::= 'a'\n");
            CliRun r = CliRun.run("compile", grm.toString(), "--json-diagnostics");
            eq(0, r.code());
            eq("", r.err());
        });
        t.test("the option is listed in the compile help", () -> {
            check(CliRun.run("compile", "--help").out().contains("--json-diagnostics"), "in help");
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
