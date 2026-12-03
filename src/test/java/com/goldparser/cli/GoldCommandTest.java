package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** {@code gold} is {@code compile --gold --conflicts shift}, without those two options. */
public final class GoldCommandTest {
    private static final String GRAMMAR = "\"Start Symbol\" = <S>\nB = 'b'\nA = 'a'\n<S> ::= A | B\n";
    private static final String AMBIGUOUS = "\"Start Symbol\" = <E>\nId = 'a'\n<E> ::= <E> Id | Id | <E>\n";

    private GoldCommandTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("gold command");
        t.test("writes the same bytes as compile --gold --conflicts shift", () -> {
            Path grm = CliRun.grammarFile("g.grm", GRAMMAR);
            Path viaGold = grm.resolveSibling("viaGold.egt");
            Path viaCompile = grm.resolveSibling("viaCompile.egt");
            eq(0, CliRun.run("gold", grm.toString(), "-o", viaGold.toString()).code());
            eq(0, CliRun.run("compile", grm.toString(), "--gold", "--conflicts", "shift", "-o", viaCompile.toString()).code());
            check(Arrays.equals(Files.readAllBytes(viaGold), Files.readAllBytes(viaCompile)), "same output");
        });
        t.test("supports the other compile options", () -> {
            Path grm = CliRun.grammarFile("o.grm", GRAMMAR);
            CliRun run = CliRun.run("gold", grm.toString(), "--format", "json", "--minimize", "--dot", "-v");
            eq(0, run.code());
            check(Files.exists(grm.resolveSibling("o.json")), "json written");
            check(Files.exists(grm.resolveSibling("o.lalr.dot")), "dot written");
        });
        t.test("rejects --gold and --conflicts", () -> {
            Path grm = CliRun.grammarFile("r.grm", GRAMMAR);
            CliRun gold = CliRun.run("gold", grm.toString(), "--gold");
            eq(2, gold.code());
            check(gold.err().contains("Unknown option: --gold"), gold.err());
            CliRun conflicts = CliRun.run("gold", grm.toString(), "--conflicts", "shift");
            eq(2, conflicts.code());
            check(conflicts.err().contains("Unknown option: --conflicts"), conflicts.err());
        });
        t.test("conflicts are resolved by shift, where compile is strict", () -> {
            Path grm = CliRun.grammarFile("c.grm", AMBIGUOUS);
            eq(0, CliRun.run("gold", grm.toString()).code());
            eq(1, CliRun.run("compile", grm.toString(), "--gold").code());
        });
        t.test("help omits the unavailable options; compile help is unchanged", () -> {
            String help = new CompileCommand().help();
            check(help.contains("--gold") && help.contains("--conflicts"), "compile help");
            String goldHelp = CompileCommand.gold().help();
            check(goldHelp.contains("Usage: " + CommandLineRunner.PROGRAM + " gold <grammar.grm>"), goldHelp);
            check(!goldHelp.contains("  --gold ") && !goldHelp.contains("--conflicts <policy>"), goldHelp);
            check(goldHelp.contains("--minimize") && goldHelp.contains("--dot"), "shared options");
        });
        return t.finish();
    }
}
