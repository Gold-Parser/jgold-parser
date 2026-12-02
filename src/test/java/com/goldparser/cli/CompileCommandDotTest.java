package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@code compile --dot} writes the NFA, DFA and LALR diagrams next to the output file. */
public final class CompileCommandDotTest {
    private CompileCommandDotTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("compile: --dot");
        t.test("writes the three diagrams named after the output file", () -> {
            Path grm = CliRun.grammarFile("dot.grm", "\"Start Symbol\" = <S>\nA = 'a'+\n<S> ::= A\n");
            eq(0, CliRun.run("compile", grm.toString(), "--dot").code());
            String nfa = Files.readString(grm.resolveSibling("dot.nfa.dot"));
            String dfa = Files.readString(grm.resolveSibling("dot.dfa.dot"));
            String lalr = Files.readString(grm.resolveSibling("dot.lalr.dot"));
            check(nfa.startsWith("digraph \"NFA\"") && nfa.contains("ε"), "nfa");
            check(dfa.startsWith("digraph \"DFA\"") && dfa.contains("doublecircle") && dfa.contains("A"), "dfa");
            check(lalr.contains("reduce <S> ::= A") && lalr.contains("lookahead: EOF"), "lalr");
        });
        t.test("no diagrams without the option", () -> {
            Path grm = CliRun.grammarFile("nodot.grm", "\"Start Symbol\" = <S>\nA = 'a'\n<S> ::= A\n");
            CliRun.run("compile", grm.toString());
            check(!Files.exists(grm.resolveSibling("nodot.nfa.dot")), "no dot");
        });
        return t.finish();
    }
}
