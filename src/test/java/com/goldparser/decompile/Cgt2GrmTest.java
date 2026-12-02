package com.goldparser.decompile;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.generator.GrammarCompiler;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.grammar.RegexNode;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.testing.CliRun;
import com.goldparser.testing.MiniTest;
import com.goldparser.testing.TestGrammars;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** {@code cgt2grm}: rebuilding a grammar from its compiled table, and the command around it. */
public final class Cgt2GrmTest {
    private static final String KEYWORDS = """
            "Start Symbol" = <S>
            Id = {Letter}{Alphanumeric}*
            <S> ::= 'if' Id 'then' Id | Id
            """;
    private static final String GROUPS = """
            "Start Symbol" = <S>
            "Case Sensitive" = False
            Id = {Letter}+
            Comment Start = '/*'
            Comment End = '*/'
            Comment Line = '//'
            <S> ::= Id <S> | Id
            """;

    private Cgt2GrmTest() { }

    private static CompiledGrammar compile(String grm) {
        return TestGrammars.compile(grm);
    }

    /** @return the source cgt2grm writes for {@code grammar} */
    private static String rebuild(CompiledGrammar grammar) {
        return new GrammarSourceWriter().write(new GrammarRebuilder().rebuild(grammar).definition());
    }

    /** Rebuilds, writes, reads the text back and compiles it. */
    private static CompiledGrammar roundTrip(CompiledGrammar grammar) {
        return GrammarCompiler.withDefaults().compile(new MetaLanguageParser().parse(rebuild(grammar)));
    }

    private static void sameLexer(String grm) {
        CompiledGrammar original = compile(grm);
        CompiledGrammar again = roundTrip(original);
        eq(java.util.Optional.empty(), DfaEquivalence.firstDifference(original, again));
        eq(original.productions().size(), again.productions().size());
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("cgt2grm");
        t.test("a rebuilt grammar scans and parses like the original", () -> {
            sameLexer(TestGrammars.CALC);
            sameLexer(TestGrammars.STATEMENTS);
            sameLexer(TestGrammars.TEXT);
            sameLexer(TestGrammars.NULLABLE);
        });
        t.test("keywords are not subtracted from the pattern of the identifier", () -> {
            String source = rebuild(compile(KEYWORDS));
            check(source.contains("Id = {Letter} {AlphaNumeric}*") || source.contains("Id = {Letter}{AlphaNumeric}*")
                    || source.contains("Id = {Letter} {Alphanumeric}*"), source);
            sameLexer(KEYWORDS);
        });
        t.test("a terminal named like its text is left to the rules", () -> {
            String source = rebuild(compile(TestGrammars.CALC));
            check(!source.contains("'+' ="), source);
            check(source.contains("<E> ::= <E> '+' <T>"), source);
        });
        t.test("lexical groups and a case-insensitive lexer survive", () -> {
            String source = rebuild(compile(GROUPS));
            check(source.contains("Comment Start = '/*'"), source);
            check(source.contains("Comment Line = '//'"), source);
            check(source.contains("\"Case Sensitive\" = False"), source);
            sameLexer(GROUPS);
        });
        t.test("a lexer with a letter alone is case-sensitive", () -> {
            check(CaseSensitivity.of(compile("\"Case Sensitive\" = True\n\"Start Symbol\" = <S>\n<S> ::= 'if'\n")), "flag");
            check(!CaseSensitivity.of(compile(GROUPS)), "insensitive");
        });
        t.test("the command writes the file, refuses to replace it and obeys --force", () -> {
            Path dir = Files.createTempDirectory("cgt2grm");
            Path table = dir.resolve("calc.egt");
            SerializationRegistry.withDefaults().save(compile(TestGrammars.CALC), table);
            Path out = dir.resolve("rebuilt.grm");
            CliRun first = CliRun.run("cgt2grm", table.toString(), "-o", out.toString());
            eq(0, first.code());
            check(Files.readString(out).contains("<E> ::="), "grammar written");
            CliRun again = CliRun.run("cgt2grm", table.toString(), "-o", out.toString());
            eq(2, again.code());
            check(again.err().contains("--force"), again.err());
            eq(0, CliRun.run("cgt2grm", table.toString(), "--force", "-o", out.toString()).code());
        });
        t.test("-o - prints, --no-comments drops the comments", () -> {
            Path dir = Files.createTempDirectory("cgt2grm");
            Path table = dir.resolve("calc.egt");
            SerializationRegistry.withDefaults().save(compile(TestGrammars.CALC), table);
            CliRun screen = CliRun.run("cgt2grm", table.toString(), "-o", "-");
            eq(0, screen.code());
            check(screen.out().startsWith("! Rebuilt from calc.egt"), screen.out());
            CliRun plain = CliRun.run("cgt2grm", table.toString(), "-o", "-", "--no-comments");
            check(!plain.out().contains("!"), plain.out());
            check(plain.out().contains("\"Start Symbol\" = <E>"), plain.out());
        });
        t.test("a missing file, a wrong extension and no file are errors with exit code 2", () -> {
            eq(2, CliRun.run("cgt2grm", "/nonexistent/x.cgt", "-o", "-").code());
            Path text = Files.createTempFile("x", ".txt");
            eq(2, CliRun.run("cgt2grm", text.toString(), "-o", "-").code());
            eq(2, CliRun.run("cgt2grm").code());
        });
        t.test("the algebra writes short expressions", () -> {
            RegexAlgebra a = new RegexAlgebra(true);
            RegexNode d = new RegexNode.Chars(CharSet.range('0', '9'));
            eq(new RegexNode.OneOrMore(d), a.concat(d, a.star(d)));
            eq(new RegexNode.Literal("ab"), a.concat(a.chars(CharSet.ofChar('a')), a.chars(CharSet.ofChar('b'))));
            eq(new RegexNode.Chars(CharSet.of("ab")), a.union(a.chars(CharSet.ofChar('a')), a.chars(CharSet.ofChar('b'))));
            eq(new RegexNode.ZeroOrOne(d), a.union(RegexAlgebra.EPSILON, d));
            RegexNode dot = new RegexNode.Literal(".");
            RegexNode fraction = a.concat(a.concat(new RegexNode.OneOrMore(d), dot), new RegexNode.OneOrMore(d));
            eq(a.concat(new RegexNode.OneOrMore(d), new RegexNode.ZeroOrOne(a.concat(dot, new RegexNode.OneOrMore(d)))),
                    a.union(new RegexNode.OneOrMore(d), fraction));
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
