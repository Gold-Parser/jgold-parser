package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Path;

/** A missing token is reported as "expected `x`, found `y`" with a help label, like rustc. */
public final class CompileCommandMissingTokenReportTest {
    private static final String MISSING_PAREN = "\"Start Symbol\" = <S>\nId = ( 'a'\nNumber = {Digit}+\n<S> ::= Id\n";

    private CompileCommandMissingTokenReportTest() { }

    private static String err(String name, String grm) throws Exception {
        Path f = CliRun.grammarFile(name, grm);
        return CliRun.run("compile", f.toString()).err().replace(f.toString(), name);
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("compile: missing token report");
        t.test("the report matches the rustc layout, with help label and unexpected-token label", () -> {
            eq("""
                    error: expected `)`, found `Number`
                     --> m.grm:2:11
                      |
                    2 | Id = ( 'a'
                      |           ^ help: add `)` here
                    3 | Number = {Digit}+
                      | ------ unexpected token

                    1 Error(s), 0 Warning(s)
                    """, err("m.grm", MISSING_PAREN));
        });
        t.test("a missing token at the end of the file has only the help label", () -> {
            eq("""
                    error: expected `)`, found end of file
                     --> m.grm:2:11
                      |
                    2 | Id = ( 'a'
                      |           ^ help: add `)` here

                    1 Error(s), 0 Warning(s)
                    """, err("m.grm", "\"Start Symbol\" = <S>\nId = ( 'a'"));
        });
        t.test("several acceptable tokens are listed and the found token is underlined", () -> {
            String out = err("m.grm", "A 'x'\nB = 'b'\n<S> ::= B\n");
            check(out.startsWith("error: expected `=` or `@=`, found `'x'`\n --> m.grm:1:3\n"), out);
            check(out.contains("1 | A 'x'\n  |   ^^^ expected `=` or `@=`\n"), out);
        });
        t.test("the same-line case underlines the found token instead of adding a help label", () -> {
            String out = err("m.grm", "{Set} 'x'\n<S> ::= 'a'\n");
            check(out.startsWith("error: expected `=`, found `'x'`\n"), out);
            check(!out.contains("help:"), out);
        });
        t.test("the JSON form carries the expected list", () -> {
            Path f = CliRun.grammarFile("m.grm", MISSING_PAREN);
            String json = CliRun.run("compile", f.toString(), "--json-diagnostics").err();
            check(json.contains("\"expected\":[\"')'\"]"), json);
            check(json.contains("\"text\":\"help: add `)` here\""), json);
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
