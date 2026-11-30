package com.goldparser.cli;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.format.GrammarFormatter;
import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** {@code fmt}: the style, what is left alone, the modes, line breaks and encodings. */
public final class FmtCommandTest {
    private static final String MESSY = "\"Name\"   =   'Calc'  \n\"Start Symbol\" = <E>\n\n\n\n"
            + "Number =  {Digit}+\nWhitespace  = {Whitespace}+\n"
            + "<E> ::= <E>   '+'  <T>\n    | <E> '-' <T>   ! minus\n  |<T>\n<T>::= Number\n\t| '(' <E> ')'\n\n\n";
    private static final String NEAT = """
            "Name"         = 'Calc'
            "Start Symbol" = <E>

            Number     = {Digit}+
            Whitespace = {Whitespace}+

            <E> ::= <E> '+' <T>
                 |  <E> '-' <T>  ! minus
                 |  <T>
            <T> ::= Number
                 |  '(' <E> ')'
            """;

    private FmtCommandTest() { }

    private static String fmt(String text) {
        return GrammarFormatter.format(text, "\n");
    }

    private static CliRun runWithStdin(String input, String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        CommandRegistry registry = new CommandRegistry().register(
                new FmtCommand(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8))));
        String[] all = new String[args.length + 1];
        all[0] = "fmt";
        System.arraycopy(args, 0, all, 1, args.length);
        int code = new CommandLineRunner(registry, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8)).run(all);
        return new CliRun(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("fmt");
        t.test("operators line up, | sits under the operator, one space between tokens", () -> {
            eq("""
                    "Name"         = 'Calc'
                    "Start Symbol" = <E>

                    Number     = {Digit}+
                    Whitespace = {Whitespace}+
                    <E> ::= <E> '+' <T>
                         |  <E> '-' <T>  ! minus
                         |  <T>
                    <T> ::= Number
                         |  '(' <E> ')'
                    """, fmt(MESSY));
        });
        t.test("formatting is idempotent", () -> {
            String once = fmt(MESSY);
            eq(once, fmt(once));
        });
        t.test("trailing comments line up, blank lines collapse, the file ends with one line break", () -> {
            String out = fmt("A = 'a'   ! one\nBcd = 'b' ! two\n\n\n\n! note   \n\n\n");
            eq("A   = 'a'  ! one\nBcd = 'b'  ! two\n\n! note\n", out);
        });
        t.test("operators of definitions separated by a blank line or a comment do not line up", () -> {
            eq("A = 'a'\n\nLonger = 'b'\n! c\nX = 'c'\n", fmt("A = 'a'\n\nLonger = 'b'\n! c\nX   =   'c'\n"));
        });
        t.test("a terminal's pattern is kept exactly, its continuation lines move with it", () -> {
            eq("String = '\"' ( {Ch}\n     | '\\' {P} )* '\"'\n",
                    fmt("String   =   '\"' ( {Ch}\n         | '\\' {P} )* '\"'\n"));
        });
        t.test("a definition with a lexical error is left alone", () -> {
            String text = "A    =    'a'\nBad   =  'oops\n   next   \n<S> ::=   A   \n";
            String out = fmt(text);
            check(out.contains("Bad   =  'oops\n   next   \n"), out);
            check(out.contains("<S> ::= A\n") && out.contains("A = 'a'\n"), out);
        });
        t.test("a rule holding something the formatter does not know is left alone", () -> {
            String text = "<S> ::=   ( A )   \n";
            eq(text, fmt(text));
        });
        t.test("block comments are kept as they are", () -> {
            String text = "!* a   comment\n     spanning lines *!\nA   = 'a'\n";
            eq("!* a   comment\n     spanning lines *!\nA = 'a'\n", fmt(text));
            String inline = "A   =  'a' !* in *!   \n";
            eq(inline, fmt(inline));
        });
        t.test("an empty file stays empty", () -> {
            eq("", fmt(""));
            eq("", fmt("\n\n  \n"));
        });
        t.test("one file prints the formatted text; the file is not touched", () -> {
            Path f = CliRun.grammarFile("a.grm", MESSY);
            CliRun r = CliRun.run("fmt", f.toString());
            eq(0, r.code());
            eq(fmt(MESSY), r.out());
            eq(MESSY, Files.readString(f));
        });
        t.test("standard input is formatted when no file is given, or '-'", () -> {
            eq(fmt(MESSY), runWithStdin(MESSY).out());
            eq(fmt(MESSY), runWithStdin(MESSY, "-").out());
            eq(1, runWithStdin(MESSY, "--check").code());
            eq(0, runWithStdin(NEAT, "--check").code());
            eq(2, runWithStdin(MESSY, "--write").code());
        });
        t.test("several files need --write or --check", () -> {
            Path a = CliRun.grammarFile("a.grm", MESSY);
            Path b = CliRun.grammarFile("b.grm", NEAT);
            CliRun r = CliRun.run("fmt", a.toString(), b.toString());
            eq(2, r.code());
            check(r.err().contains("--write or --check"), r.err());
        });
        t.test("--check lists the files that need formatting and exits 1, and writes nothing", () -> {
            Path a = CliRun.grammarFile("a.grm", MESSY);
            Path b = CliRun.grammarFile("b.grm", NEAT);
            CliRun r = CliRun.run("fmt", "--check", a.toString(), b.toString());
            eq(1, r.code());
            eq(a + System.lineSeparator(), r.out());
            eq(MESSY, Files.readString(a));
            eq(0, CliRun.run("fmt", "-c", b.toString()).code());
        });
        t.test("--write rewrites only the files that change", () -> {
            Path a = CliRun.grammarFile("a.grm", MESSY);
            Path b = CliRun.grammarFile("b.grm", NEAT);
            long before = Files.getLastModifiedTime(b).toMillis();
            eq(0, CliRun.run("fmt", "--write", a.toString(), b.toString()).code());
            eq(fmt(MESSY), Files.readString(a));
            eq(NEAT, Files.readString(b));
            eq(before, Files.getLastModifiedTime(b).toMillis());
            eq(0, CliRun.run("fmt", "-c", a.toString(), b.toString()).code());
            eq(2, CliRun.run("fmt", "-w", "-c", a.toString()).code());
        });
        t.test("line breaks: the file's own are kept, --eol overrides", () -> {
            Path crlf = CliRun.grammarFile("c.grm", MESSY.replace("\n", "\r\n"));
            eq(fmt(MESSY).replace("\n", "\r\n"), CliRun.run("fmt", crlf.toString()).out());
            eq(fmt(MESSY), CliRun.run("fmt", "--eol", "lf", crlf.toString()).out());
            Path lf = CliRun.grammarFile("l.grm", MESSY);
            eq(fmt(MESSY).replace("\n", "\r\n"), CliRun.run("fmt", "--eol=crlf", lf.toString()).out());
            eq(2, CliRun.run("fmt", "--eol", "cr", lf.toString()).code());
        });
        t.test("a UTF-8 byte-order mark and UTF-16 are kept", () -> {
            Path dir = Files.createTempDirectory("fmt");
            Path u8 = dir.resolve("u8.grm");
            byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
            byte[] body = ("A   =  'ä'\n").getBytes(StandardCharsets.UTF_8);
            Files.write(u8, concat(bom, body));
            eq(0, CliRun.run("fmt", "-w", u8.toString()).code());
            eq(Arrays.toString(concat(bom, "A = 'ä'\n".getBytes(StandardCharsets.UTF_8))),
                    Arrays.toString(Files.readAllBytes(u8)));
            Path u16 = dir.resolve("u16.grm");
            Files.write(u16, concat(new byte[] {(byte) 0xFF, (byte) 0xFE}, "A   =  'a'\r\n".getBytes(StandardCharsets.UTF_16LE)));
            eq(0, CliRun.run("fmt", "-w", u16.toString()).code());
            eq(Arrays.toString(concat(new byte[] {(byte) 0xFF, (byte) 0xFE}, "A = 'a'\r\n".getBytes(StandardCharsets.UTF_16LE))),
                    Arrays.toString(Files.readAllBytes(u16)));
        });
        t.test("a file that is not valid text is an error, the others are still done", () -> {
            Path dir = Files.createTempDirectory("fmt");
            Path bad = dir.resolve("bad.grm");
            Files.write(bad, new byte[] {(byte) 0xC3, 0x28});
            Path good = dir.resolve("good.grm");
            Files.writeString(good, MESSY);
            CliRun r = CliRun.run("fmt", "--write", bad.toString(), good.toString());
            eq(2, r.code());
            check(r.err().contains("bad.grm"), r.err());
            eq(fmt(MESSY), Files.readString(good));
        });
        t.test("the sample grammars format to something that formats to itself", () -> {
            try (var files = Files.list(Path.of("samples"))) {
                for (Path f : files.filter(p -> p.toString().endsWith(".grm")).toList()) {
                    String once = GrammarFormatter.format(Files.readString(f), "\n");
                    eq(once, GrammarFormatter.format(once, "\n"));
                }
            }
        });
        t.test("fmt --help prints the help text", () -> {
            CliRun r = CliRun.run("fmt", "/?");
            eq(0, r.code());
            check(r.out().contains("Several files need --write or --check."), r.out());
        });
        return t.finish();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
