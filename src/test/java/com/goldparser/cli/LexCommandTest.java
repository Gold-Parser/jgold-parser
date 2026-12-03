package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.io.SerializationRegistry;
import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** {@code lex}: token listing, filters, language and source selection, folders and usage errors. */
public final class LexCommandTest {
    private static final String GRAMMAR = """
            "Start Symbol" = <E>
            Number = {Digit}+
            Whitespace = {Whitespace}+
            Comment Start = '/*'
            Comment End = '*/'
            Comment Line = '//'
            <E> ::= <E> '+' Number | Number
            """;

    private LexCommandTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("lex");
        t.test("lists every token with its span, offsets, symbol and text", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            CliRun r = CliRun.run("lex", grm.toString(), "--text", "1 + 22");
            eq(0, r.code());
            eq(List.of("1:1-1:2 [0,1) Number \"1\"",
                    "1:2-1:3 [1,2) Whitespace (Whitespace) \" \"",
                    "1:3-1:4 [2,3) '+' \"+\"",
                    "1:4-1:5 [3,4) Whitespace (Whitespace) \" \"",
                    "1:5-1:7 [4,6) Number \"22\"",
                    "1:7-1:7 [6,6) EOF (End Of File) \"\""), lines(r.out()));
        });
        t.test("--text unescapes \\n and later lines count from 1", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            CliRun r = CliRun.run("lex", grm.toString(), "-e", "1\\n2", "--significant", "--no-eof");
            eq(List.of("1:1-1:2 [0,1) Number \"1\"", "2:1-2:2 [2,3) Number \"2\""), lines(r.out()));
        });
        t.test("an unrecognised character is an Error token and the exit code is 1", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            CliRun r = CliRun.run("lex", grm.toString(), "--text", "1 $ 2", "--errors-only");
            eq(1, r.code());
            eq(List.of("1:3-1:4 [2,3) Error (Error) \"$\""), lines(r.out()));
        });
        t.test("comments are tagged and --significant hides them", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            CliRun all = CliRun.run("lex", grm.toString(), "--text", "1 /* x */ // y\\n2", "--no-eof");
            eq(0, all.code());
            check(all.out().contains("'Comment Start' (Group Start) in block comment  \"/*\""), all.out());
            check(all.out().contains("Comment (Whitespace) in block comment") && all.out().contains("\" x \""),
                    "block text");
            check(all.out().contains("'Comment Line' (Group Start) in line comment"), "line comment");
            CliRun significant = CliRun.run("lex", grm.toString(), "--text", "1 /* x */ // y\\n2", "-s", "--no-eof");
            eq(List.of("1:1-1:2 [0,1) Number \"1\"", "2:1-2:2 [15,16) Number \"2\""), lines(significant.out()));
        });
        t.test("a comment left open is one Error token", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            CliRun r = CliRun.run("lex", grm.toString(), "--text", "1 /* x", "--no-eof", "-s");
            eq(1, r.code());
            eq(List.of("1:1-1:2 [0,1) Number \"1\"", "1:3-1:7 [2,6) Error (Error) \"/* x\""), lines(r.out()));
        });
        t.test("a source file with --lang, and a language inferred from its extension", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = Files.writeString(grm.resolveSibling("a.calc"), "7");
            eq(List.of("1:1-1:2 [0,1) Number \"7\"", "1:2-1:2 [1,1) EOF (End Of File) \"\""),
                    lines(CliRun.run("lex", src.toString(), "--lang", grm.toString()).out()));
            eq(List.of("1:1-1:2 [0,1) Number \"7\"", "1:2-1:2 [1,1) EOF (End Of File) \"\""),
                    lines(CliRun.run("lex", grm.toString(), src.toString()).out()));
            String previous = System.setProperty(LanguageLocator.DIR_PROPERTY, grm.getParent().toString());
            try {
                eq(0, CliRun.run("lex", src.toString()).code());
            } finally {
                restore(previous);
            }
        });
        t.test("the text comes from standard input when no file or --text is given", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
            LexCommand command = new LexCommand(SerializationRegistry.withDefaults(),
                    new ByteArrayInputStream("1 + 2".getBytes(StandardCharsets.UTF_8)));
            int code = new CommandLineRunner(new CommandRegistry().register(command), stream, stream)
                    .run("lex", grm.toString(), "--significant", "--no-eof");
            eq(0, code);
            eq(3, lines(out.toString(StandardCharsets.UTF_8)).size());
        });
        t.test("a folder lexes each file under a header and prints the totals", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            write(grm, "cases/a.calc", "1");
            write(grm, "cases/sub/b.calc", "$");
            write(grm, "cases/c.txt", "1");
            CliRun r = CliRun.run("lex", grm.toString(), grm.resolveSibling("cases").toString(), "--ext", ".calc",
                    "--no-eof");
            eq(1, r.code());
            check(r.out().contains("== " + grm.resolveSibling("cases/a.calc") + " =="), r.out());
            check(r.out().contains("== " + grm.resolveSibling("cases/sub/b.calc") + " =="), r.out());
            check(!r.out().contains("c.txt"), "extension filter");
            check(r.out().contains("1 lexed, 1 with lexical errors, 0 skipped"), r.out());
        });
        t.test("a grammar with errors is reported against the grammar file", () -> {
            Path grm = CliRun.grammarFile("bad.grm", "Number = {Nope}+\n<E> ::= Number\n");
            CliRun r = CliRun.run("lex", grm.toString(), "--text", "1");
            eq(1, r.code());
            check(r.err().contains("Undefined set {Nope}") && r.out().isEmpty(), r.err());
        });
        t.test("usage errors exit with 2", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            Path src = Files.writeString(grm.resolveSibling("a.calc"), "7");
            eq(2, CliRun.run("lex").code());
            eq(2, CliRun.run("lex", grm.toString(), src.toString(), "--text", "1").code());
            eq(2, CliRun.run("lex", grm.toString(), "--text", "1", "--ext", "calc").code());
            eq(2, CliRun.run("lex", grm.toString(), "--text", "1", "--lang", grm.toString()).code());
            eq(2, CliRun.run("lex", grm.toString(), "--watch").code());
            eq(2, CliRun.run("lex", src.toString(), "extra", "--lang", grm.toString()).code());
        });
        t.test("a missing source file fails with 1", () -> {
            Path grm = CliRun.grammarFile("calc.grm", GRAMMAR);
            CliRun r = CliRun.run("lex", grm.toString(), grm.resolveSibling("nope.calc").toString());
            eq(1, r.code());
            check(r.err().contains("cannot read"), r.err());
        });
        return t.finish();
    }

    /** @return the output's lines with runs of spaces squeezed, so the test does not depend on column padding */
    private static List<String> lines(String output) {
        return output.lines().map(line -> line.replaceAll(" {2,}", " ")).toList();
    }

    private static void write(Path beside, String name, String content) throws IOException {
        Path file = beside.resolveSibling(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static void restore(String previous) {
        if (previous == null) {
            System.clearProperty(LanguageLocator.DIR_PROPERTY);
        } else {
            System.setProperty(LanguageLocator.DIR_PROPERTY, previous);
        }
    }
}
