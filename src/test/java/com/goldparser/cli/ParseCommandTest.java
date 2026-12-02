package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code parse}: language lookup, saved tree, underlined errors, JSON mode and folders. */
public final class ParseCommandTest {
    private static final String GRAMMAR = "\"Start Symbol\" = <E>\nNumber = {Digit}+\nWhitespace = {Whitespace}+\n"
            + "<E> ::= <E> '+' Number | Number\n";

    private ParseCommandTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("parse");
        t.test("an accepted file saves its tree next to it", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = write(grm, "ok.calc", "1 + 2\n");
            CliRun r = CliRun.run("parse", src.toString(), "--lang", grm.toString());
            eq(0, r.code());
            check(Files.exists(Path.of(src + ".tree")), "tree saved");
        });
        t.test("--print shows the tree on stdout and saves no file", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = write(grm, "printed.calc", "1 + 2\n");
            CliRun r = CliRun.run("parse", src.toString(), "--lang", grm.toString(), "-p");
            eq(0, r.code());
            check(r.out().startsWith("<E> ::= "), "tree printed");
            check(!Files.exists(Path.of(src + ".tree")), "no file");
        });
        t.test("every error is shown with its source line underlined", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = write(grm, "bad.calc", "1 + +\n2 $ 3\n");
            CliRun r = CliRun.run("parse", src.toString(), "--lang=" + grm);
            eq(1, r.code());
            check(r.err().contains("1 | 1 + +") && r.err().contains("2 | 2 $ 3"), "source lines");
            check(r.err().contains("2 Error(s), 0 Warning(s)"), "count");
        });
        t.test("--json-diagnostics prints one JSON line on stdout and nothing on stderr", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = write(grm, "bad.calc", "1 +\n");
            CliRun r = CliRun.run("parse", src.toString(), "--lang", grm.toString(), "--json-diagnostics");
            eq(1, r.code());
            check(r.out().startsWith("{\"file\":") && r.out().strip().lines().count() == 1, "json");
            eq("", r.err());
        });
        t.test("the language is found by the source extension in --lang-dir", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = write(grm, "ok.calc", "1\n");
            eq(0, CliRun.run("parse", src.toString(), "--lang-dir", grm.getParent().toString()).code());
        });
        t.test("a grammar with errors is reported against the grammar file", () -> {
            Path grm = CliRun.grammarFile("calc.grm", "Number = {Nope}+\n<E> ::= Number\n");
            Path src = write(grm, "ok.calc", "1\n");
            CliRun r = CliRun.run("parse", src.toString(), "--lang", grm.toString());
            eq(1, r.code());
            check(r.err().contains("Undefined set {Nope}") && r.err().contains(grm.toString()), "grammar error");
        });
        t.test("a folder prints PASS/FAIL per file and the totals", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            write(grm, "cases/a.calc", "1\n");
            write(grm, "cases/b.calc", "+\n");
            CliRun r = CliRun.run("parse", grm.resolveSibling("cases").toString(), "--lang", grm.toString(),
                    "--ext", "calc");
            eq(1, r.code());
            check(r.out().contains("PASS ") && r.out().contains("FAIL "), "lines");
            check(r.out().contains("1 passed, 1 failed, 0 skipped"), "totals");
        });
        return t.finish();
    }

    private static Path write(Path beside, String name, String content) throws java.io.IOException {
        Path file = beside.resolveSibling(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }
}
