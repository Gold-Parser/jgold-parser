package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Path;

/** {@code compile} lists every error of a grammar file in one run. */
public final class CompileCommandMultipleErrorsTest {
    private static final String TWO_ERRORS = "A = {Nope}\nB = 'b'\nC = {Missing}\n<S> ::= B\n";

    private CompileCommandMultipleErrorsTest() { }

    private static int count(String text, String needle) {
        return text.split(java.util.regex.Pattern.quote(needle), -1).length - 1;
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("compile: multiple errors");
        t.test("both errors are reported in one run", () -> {
            Path grm = CliRun.grammarFile("two.grm", TWO_ERRORS);
            String err = CliRun.run("compile", grm.toString()).err();
            check(err.contains("Undefined set {Nope}") && err.contains("Undefined set {Missing}"), err);
        });
        t.test("each error shows its own source line", () -> {
            Path grm = CliRun.grammarFile("two.grm", TWO_ERRORS);
            String err = CliRun.run("compile", grm.toString()).err();
            check(err.contains("1 | A = {Nope}\n") && err.contains("3 | C = {Missing}\n"), err);
        });
        t.test("a closing line counts the errors", () -> {
            Path grm = CliRun.grammarFile("two.grm", TWO_ERRORS);
            check(CliRun.run("compile", grm.toString()).err().endsWith("error: aborting due to 2 previous errors\n"),
                    "count line");
        });
        t.test("the exit code is 1", () -> {
            eq(1, CliRun.run("compile", CliRun.grammarFile("two.grm", TWO_ERRORS).toString()).code());
        });
        t.test("a single error has no count line", () -> {
            Path grm = CliRun.grammarFile("one.grm", "A = {Nope}\n<S> ::= 'a'\n");
            check(!CliRun.run("compile", grm.toString()).err().contains("aborting"), "no count");
        });
        t.test("errors of different kinds in one file are all shown", () -> {
            Path grm = CliRun.grammarFile("mixed.grm", "A = 'abc\nB = {Nope}\n<S> ::= B ?\n");
            String err = CliRun.run("compile", grm.toString()).err();
            eq(3, count(err, "error: ") - 1);
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
