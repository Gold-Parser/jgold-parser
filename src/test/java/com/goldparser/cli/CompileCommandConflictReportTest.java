package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Path;

/** Table conflicts are reported at the rules involved. */
public final class CompileCommandConflictReportTest {
    private static final String DANGLING_ELSE = """
            "Name"         = 'Dangling else (ambiguous)'
            "Start Symbol" = <Stmt>

            <Stmt> ::= 'if' Id 'then' <Stmt>
                    |  'if' Id 'then' <Stmt> 'else' <Stmt>
                    |  Id

            Id = {Letter}+
            """;

    private CompileCommandConflictReportTest() { }

    private static String err(String grm) throws Exception {
        Path f = CliRun.grammarFile("c.grm", grm);
        return CliRun.run("compile", f.toString()).err().replace(f.toString(), "c.grm");
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("compile: conflict report");
        t.test("a dangling else marks the reducing and the shifting alternative", () -> {
            eq("""
                    error: Shift/reduce conflict in state 6 on else
                     --> c.grm:4:12
                      |
                    4 | <Stmt> ::= 'if' Id 'then' <Stmt>
                      |            ^^^^^^^^^^^^^^^^^^^^^ can reduce here
                    5 |         |  'if' Id 'then' <Stmt> 'else' <Stmt>
                      |            ----------------------------------- or shift else here
                      = shift to state 7
                      = reduce <Stmt> ::= if Id then <Stmt>
                      = strict mode: conflicts are errors

                    1 Error(s), 0 Warning(s)
                    """, err(DANGLING_ELSE));
        });
        t.test("when one rule both reduces and shifts it is marked once", () -> {
            String out = err("\"Start Symbol\" = <E>\n<E> ::= <E> '+' <E> | n\n");
            check(out.contains("^^^^^^^^^^^ can reduce here, or shift '+' further on"), out);
        });
        t.test("a reduce/reduce conflict marks both rules", () -> {
            String out = err("\"Start Symbol\" = <S>\n<S> ::= <A> | <B>\n<A> ::= 'x'\n<B> ::= 'x'\n");
            check(out.startsWith("error: Reduce/reduce conflict"), out);
            check(out.contains("can reduce here") && out.contains("or reduce here"), out);
        });
        t.test("the conflict is a located error in JSON too", () -> {
            Path f = CliRun.grammarFile("c.grm", DANGLING_ELSE);
            String json = CliRun.run("compile", f.toString(), "--json-diagnostics").err();
            check(json.contains("\"position\":{\"line\":4,\"column\":12"), json);
            check(json.contains("\"text\":\"or shift else here\",\"primary\":false"), json);
        });
        t.test("the conflict is not reported when a strategy resolves it", () -> {
            Path f = CliRun.grammarFile("c.grm", DANGLING_ELSE);
            eq(0, CliRun.run("compile", f.toString(), "--conflicts", "shift").code());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
