package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code lint}: each check, the exit codes, {@code --skip}, JSON, and a compiled table as input. */
public final class LintCommandTest {
    private static final String CLEAN = """
            "Start Symbol" = <S>
            Id = {Letter}+
            <S> ::= <Item> <S> | <Item>
            <Item> ::= Id ';'
            """;
    private static final String DANGLING_ELSE = """
            "Start Symbol" = <Stmt>
            Id = {Letter}+
            <Stmt> ::= 'if' Id 'then' <Stmt>
                    |  'if' Id 'then' <Stmt> 'else' <Stmt>
                    |  Id
            """;

    private LintCommandTest() { }

    private static CliRun lint(String grm, String... options) throws Exception {
        Path f = CliRun.grammarFile("g.grm", grm);
        String[] args = new String[options.length + 2];
        args[0] = "lint";
        System.arraycopy(options, 0, args, 1, options.length);
        args[args.length - 1] = f.toString();
        CliRun r = CliRun.run(args);
        return new CliRun(r.code(), r.out().replace(f.toString(), "g.grm"), r.err().replace(f.toString(), "g.grm"));
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("lint");
        t.test("a clean grammar prints nothing and exits 0", () -> {
            CliRun r = lint(CLEAN);
            eq(0, r.code());
            eq("", r.out());
        });
        t.test("an unused terminal is shown at its definition", () -> {
            CliRun r = lint(CLEAN + "Spare = {Digit}+\n");
            eq(1, r.code());
            eq("""
                    warning[unused-terminal]: Terminal Spare is not used by any rule
                     --> g.grm:5:1
                      |
                    5 | Spare = {Digit}+
                      | ^^^^^ never used

                    0 Error(s), 1 Warning(s)
                    """, r.out());
        });
        t.test("an unreachable non-terminal is reported", () -> {
            CliRun r = lint(CLEAN + "<Lost> ::= Id\n");
            check(r.out().contains("warning[unreachable]: Non-terminal <Lost> cannot be reached"), r.out());
        });
        t.test("recursion without a base case is non-productive, an error for the start symbol", () -> {
            CliRun r = lint("\"Start Symbol\" = <S>\n<S> ::= <S> 'a'\n", "--skip", "left-recursion");
            check(r.out().startsWith("error[non-productive]: The start symbol <S> derives no sentence"), r.out());
            eq(1, r.code());
            CliRun other = lint(CLEAN + "<Loop> ::= <Loop> Id\n", "--skip", "unreachable,left-recursion");
            check(other.out().contains("warning[non-productive]: Non-terminal <Loop>"), other.out());
        });
        t.test("left recursion: direct, indirect and hidden behind an empty symbol", () -> {
            check(lint("\"Start Symbol\" = <E>\n<E> ::= <E> 'a' | 'b'\n").out()
                    .contains("<E> is directly left-recursive"), "direct");
            String indirect = lint("\"Start Symbol\" = <A>\n<A> ::= <B> 'x' | 'y'\n<B> ::= <A> 'z'\n").out();
            check(indirect.contains("<A> is indirectly left-recursive") && indirect.contains("<A> -> <B> -> <A>"), indirect);
            String hidden = lint("\"Start Symbol\" = <A>\n<A> ::= <N> <A> 'x' | 'y'\n<N> ::= <>\n").out();
            check(hidden.contains("hidden behind something that can be empty"), hidden);
        });
        t.test("--skip turns a check off, and an unknown check is a usage error", () -> {
            String grm = "\"Start Symbol\" = <E>\n<E> ::= <E> 'a' | 'b'\n";
            eq(1, lint(grm).code());
            eq(0, lint(grm, "--skip", "left-recursion").code());
            eq(0, lint(grm, "--skip=unused-terminal,left-recursion").code());
            eq(2, lint(grm, "--skip", "nonsense").code());
        });
        t.test("a dangling else is reported with the shortest nested input", () -> {
            CliRun r = lint(DANGLING_ELSE);
            eq(1, r.code());
            check(r.out().contains("warning[conflict]: Shift/reduce conflict on else"), r.out());
            check(r.out().contains("shortest input: if Id then if Id then Id else"), r.out());
            check(r.out().contains("can reduce here") && r.out().contains("or shift else here"), r.out());
            check(r.out().contains("reduce <Stmt> ::= if Id then <Stmt>"), r.out());
            eq(0, lint(DANGLING_ELSE, "--skip", "conflict").code());
        });
        t.test("the rule that loses a reduce/reduce conflict is never reduced", () -> {
            CliRun r = lint("\"Start Symbol\" = <S>\n<S> ::= <A> | <B>\n<A> ::= 'x'\n<B> ::= 'x'\n");
            check(r.out().contains("Reduce/reduce conflict on EOF"), r.out());
            check(r.out().contains("shortest input: x"), r.out());
            check(r.out().contains("warning[never-reduced]: Rule <B> ::= x is never reduced"), r.out());
            check(r.out().contains("it loses the conflict on EOF"), r.out());
            String only = lint("\"Start Symbol\" = <S>\n<S> ::= <A> | <B>\n<A> ::= 'x'\n<B> ::= 'x'\n",
                    "--skip", "conflict").out();
            check(!only.contains("conflict on") || only.contains("it loses"), only);
        });
        t.test("--json-diagnostics prints one document on stdout with the check as code", () -> {
            CliRun r = lint(CLEAN + "Spare = {Digit}+\n", "--json-diagnostics");
            eq(1, r.code());
            check(r.out().startsWith("{\"file\":") && r.out().contains("\"code\":\"unused-terminal\""), r.out());
            check(r.out().contains("\"position\":{\"line\":5,\"column\":1"), r.out());
            eq("", r.err());
            check(lint(CLEAN, "--json-diagnostics").out().contains("\"diagnostics\":[]"), "empty list");
        });
        t.test("a grammar that does not compile, or a missing file, exits 2", () -> {
            CliRun r = lint("<S> ::= <T>\n");
            eq(2, r.code());
            check(r.err().contains("error"), r.err());
            eq(2, CliRun.run("lint", "/no/such/file.grm").code());
            eq(2, CliRun.run("lint").code());
        });
        t.test("a compiled .cgt is linted without source lines, and has no conflict check", () -> {
            Path grm = CliRun.grammarFile("e.grm", "\"Start Symbol\" = <E>\nSpare = {Digit}+\n<E> ::= <E> 'a' | 'b'\n");
            Path cgt = grm.resolveSibling("e.cgt");
            eq(0, CliRun.run("compile", grm.toString(), "-o", cgt.toString()).code());
            CliRun r = CliRun.run("lint", cgt.toString());
            eq(1, r.code());
            check(r.out().contains("warning[unused-terminal]: Terminal Spare is not used by any rule"), r.out());
            check(r.out().contains("warning[left-recursion]: <E> is directly left-recursive"), r.out());
            check(!r.out().contains("-->"), r.out());
            Path shifted = CliRun.grammarFile("d.grm", DANGLING_ELSE);
            Path dcgt = shifted.resolveSibling("d.cgt");
            eq(0, CliRun.run("compile", shifted.toString(), "-o", dcgt.toString(), "--conflicts", "shift").code());
            eq(0, CliRun.run("lint", dcgt.toString()).code());
            check(Files.exists(dcgt), "written");
        });
        t.test("lint --help prints the help text", () -> {
            CliRun r = CliRun.run("lint", "/?");
            eq(0, r.code());
            check(r.out().contains("lint [options] <grammar.grm | language.cgt>"), r.out());
            check(r.out().contains("never-reduced"), r.out());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
