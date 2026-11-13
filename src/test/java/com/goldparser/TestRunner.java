package com.goldparser;

import com.goldparser.cli.Command;
import com.goldparser.cli.CommandLineRunner;
import com.goldparser.cli.CommandRegistry;
import com.goldparser.engine.LalrParser;
import com.goldparser.engine.ParseError;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.Reduction;
import com.goldparser.demo.ExpressionEvaluator;
import com.goldparser.generator.Associativity;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.PrecedenceStrategy;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.grammar.GrammarBuilder;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.io.CgtSerializationStrategy;
import com.goldparser.io.JsonSerializationStrategy;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.visitor.SourceTextVisitor;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Dependency-free test runner (the project allows no third-party libraries, so no JUnit).
 * Exit code is non-zero if any test fails.
 */
public final class TestRunner {
    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    private interface Body { void run() throws Exception; }

    private static void test(String name, Body body) {
        try {
            body.run();
            passed++;
            System.out.println("  PASS " + name);
        } catch (Throwable t) {
            failures.add(name + ": " + t);
            System.out.println("  FAIL " + name + " -> " + t);
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static final String CALC = """
            "Case Sensitive" = False
            "Start Symbol" = <E>
            Number = {Digit}+ ('.' {Digit}+)?
            <E> ::= <E> '+' <T> | <E> '-' <T> | <T>
            <T> ::= <T> '*' <F> | <T> '/' <F> | <F>
            <F> ::= '-' <F> | '(' <E> ')' | Number
            """;

    private static CompiledGrammar compile(String grm) {
        return GrammarCompiler.withDefaults().compile(new MetaLanguageParser().parse(grm));
    }

    private static double eval(CompiledGrammar g, String input) {
        return new LalrParser(g).parse(input).orElseThrow().accept(new ExpressionEvaluator());
    }

    public static void main(String[] args) throws Exception {
        System.out.println("CharSet");
        test("union/minus/contains", () -> {
            CharSet a = CharSet.range('a', 'f').union(CharSet.of("xyz"));
            check(a.contains('c') && a.contains('y') && !a.contains('g'), "contains");
            CharSet b = a.minus(CharSet.range('c', 'd'));
            check(!b.contains('c') && b.contains('b') && b.contains('e'), "minus");
            eq(CharSet.range(1, 5), CharSet.of("\u0001\u0002\u0003\u0004\u0005"));
        });

        System.out.println("Meta-language front end");
        test("quote escapes in sets and strings", () -> {
            CompiledGrammar g = compile("""
                    {Str} = {Printable} - ['']
                    Id = ''{Str}*''
                    <S> ::= Id
                    """);
            check(new LalrParser(g).parse("'abc'").isAccepted(), "quoted string accepted");
        });
        test("syntax error reports the line", () -> {
            try {
                new MetaLanguageParser().parse("Id = {Nope}+\n<S> ::= Id");
                throw new AssertionError("expected failure");
            } catch (GrammarSyntaxException e) {
                eq(1, e.line());
            }
        });

        System.out.println("Compile + parse");
        CompiledGrammar calc = compile(CALC);
        test("precedence and associativity of stratified grammar", () -> {
            eq(7.0, eval(calc, "1 + 2 * 3"));
            eq(9.0, eval(calc, "(1 + 2) * 3"));
            eq(1.0, eval(calc, "8 - 4 - 3"));
            eq(2.0, eval(calc, "16 / 4 / 2"));
            eq(-20.0, eval(calc, "-(2+3)*4"));
        });
        test("case-insensitive keywords", () -> {
            CompiledGrammar g = compile("\"Case Sensitive\" = False\n<S> ::= hello world");
            check(new LalrParser(g).parse("HeLLo WORLD").isAccepted(), "mixed case");
        });
        test("reduction tree keeps production references", () -> {
            Reduction root = new LalrParser(calc).parse("1+2").orElseThrow();
            eq("<E> ::= <E> '+' <T>", root.describe());
            eq("1 + 2", root.accept(new SourceTextVisitor()));
        });
        test("syntax error lists expected symbols with position", () -> {
            ParseResult r = new LalrParser(calc).parse("1 +\n  * 2");
            ParseError.SyntaxError e = (ParseError.SyntaxError) ((ParseResult.Rejected) r).error();
            eq(2, e.position().line());
            eq(3, e.position().column());
            check(e.expected().stream().anyMatch(s -> s.name().equals("Number")), "Number expected");
        });
        test("lexical error", () -> {
            ParseResult r = new LalrParser(calc).parse("1 # 2");
            check(((ParseResult.Rejected) r).error() instanceof ParseError.LexicalError, "lexical");
        });
        test("empty input with nullable start", () -> {
            CompiledGrammar g = compile("<List> ::= 'a' <List> | <>");
            check(new LalrParser(g).parse("").isAccepted(), "empty");
            check(new LalrParser(g).parse("a a a").isAccepted(), "aaa");
        });
        test("keyword beats identifier pattern", () -> {
            CompiledGrammar g = compile("Id = {Letter}+\n<S> ::= if Id");
            check(new LalrParser(g).parse("if x").isAccepted(), "if x");
            check(!new LalrParser(g).parse("x x").isAccepted(), "x x rejected");
        });

        System.out.println("Lexical groups");
        test("block, nested block and line comments", () -> {
            CompiledGrammar g = compile("""
                    Id = {Letter}+
                    Comment Start = '/*'
                    Comment End = '*/'
                    Comment Line = '//'
                    <S> ::= <S> Id | Id
                    """);
            LalrParser p = new LalrParser(g);
            check(p.parse("a /* skip me */ b // tail\n c").isAccepted(), "comments skipped");
            check(!p.parse("a /* never closed").isAccepted(), "runaway group is an error");
            Reduction r = p.parse("a // only\n").orElseThrow();
            eq("a", r.accept(new SourceTextVisitor()));
        });
        test("nesting attribute", () -> {
            CompiledGrammar g = compile("""
                    Id = {Letter}+
                    Comment Start = '(*'
                    Comment End = '*)'
                    Comment Block @= { Nesting = All }
                    <S> ::= <S> Id | Id
                    """);
            check(new LalrParser(g).parse("a (* x (* y *) z *) b").isAccepted(), "nested");
        });

        System.out.println("Conflicts");
        GrammarDefinition ambiguous = GrammarBuilder.grammar("amb").startSymbol("E")
                .terminal("N", com.goldparser.grammar.RegexNode.plus(com.goldparser.grammar.RegexNode.set(CharSet.range('0', '9'))))
                .rule("E").alt("<E>", "'+'", "<E>").alt("<E>", "'*'", "<E>").alt("N").done().build();
        test("strict strategy rejects ambiguity", () -> {
            try {
                GrammarCompiler.withDefaults().compile(ambiguous);
                throw new AssertionError("expected conflicts");
            } catch (GrammarCompilationException e) {
                check(e.getMessage().contains("Shift/reduce"), e.getMessage());
            }
        });
        test("precedence strategy", () -> {
            CompiledGrammar g = GrammarCompiler.builder().conflictStrategy(new PrecedenceStrategy()
                    .level(1, Associativity.LEFT, "+").level(2, Associativity.LEFT, "*")).build().compile(ambiguous);
            eq(7.0, eval(g, "1 + 2 * 3"));
            eq(5.0, eval(g, "1 * 2 + 3"));
        });
        test("shift-over-reduce strategy makes + right-nested", () -> {
            CompiledGrammar g = GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                    .build().compile(ambiguous);
            Reduction root = new LalrParser(g).parse("1+2+3").orElseThrow();
            eq("<E> ::= <E> '+' <E>", root.describe());
            eq("1", root.child(0).accept(new SourceTextVisitor()));
        });
        test("dangling else is reported", () -> {
            List<String> seen = new ArrayList<>();
            CompiledGrammar g = GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                    .listener(new GenerationListener() {
                        @Override public void conflictDetected(com.goldparser.generator.Conflict c) { seen.add(c.describe()); }
                    }).build().compile(new MetaLanguageParser().parse("""
                            "Start Symbol" = <S>
                            <S> ::= if x then <S> | if x then <S> else <S> | y
                            """));
            eq(1, seen.size());
            check(new LalrParser(g).parse("if x then if x then y else y").isAccepted(), "parses");
        });

        System.out.println("Serialization");
        test("CGT round trip is identical", () -> {
            CgtSerializationStrategy s = new CgtSerializationStrategy();
            eq(calc, s.fromBytes(s.toBytes(calc)));
        });
        test("JSON round trip is identical", () -> {
            JsonSerializationStrategy s = new JsonSerializationStrategy();
            eq(calc, s.fromBytes(s.toBytes(calc)));
        });
        test("reloaded grammars parse (comments survive CGT)", () -> {
            CompiledGrammar g = compile("Id = {Letter}+\nComment Line = '//'\nComment Start = '/*'\nComment End = '*/'\n<S> ::= <S> Id | Id");
            for (var s : List.of(new CgtSerializationStrategy(), new JsonSerializationStrategy())) {
                CompiledGrammar back = s.fromBytes(s.toBytes(g));
                check(new LalrParser(back).parse("a /* c */ b // d\n e").isAccepted(), s.formatName());
            }
        });
        test("registry selects by extension", () -> {
            Path dir = Files.createTempDirectory("gp");
            SerializationRegistry reg = SerializationRegistry.withDefaults();
            for (String ext : List.of("cgt", "json")) {
                Path f = dir.resolve("calc." + ext);
                reg.save(calc, f);
                eq(calc, reg.load(f));
            }
        });

        System.out.println("Command line");
        record Cli(int code, String out, String err) { }
        java.util.function.Function<String[], Cli> cli = a -> {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ByteArrayOutputStream e = new ByteArrayOutputStream();
            int code = new CommandLineRunner(CommandRegistry.withDefaults(), new PrintStream(o), new PrintStream(e)).run(a);
            return new Cli(code, o.toString(), e.toString());
        };
        test("no arguments prints usage with exit 2", () -> {
            Cli r = cli.apply(new String[0]);
            eq(2, r.code());
            check(r.err().contains("compile") && r.err().contains("dumpcgt"), r.err());
        });
        test("unknown command", () -> eq(2, cli.apply(new String[] {"nope"}).code()));
        test("command --help", () -> {
            Cli r = cli.apply(new String[] {"compile", "--help"});
            eq(0, r.code());
            check(r.out().contains("--output"), r.out());
        });
        test("compile then dumpcgt", () -> {
            Path dir = Files.createTempDirectory("cli");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            Cli c = cli.apply(new String[] {"compile", grm.toString()});
            eq(0, c.code());
            check(Files.exists(dir.resolve("calc.cgt")), "default output name");
            Cli d = cli.apply(new String[] {"dumpcgt", dir.resolve("calc.cgt").toString()});
            eq(0, d.code());
            check(d.out().contains("<E> ::= <E> '+' <T>") && d.out().contains("LALR states"), d.out());
        });
        test("compile reports conflicts (exit 1) unless --conflicts shift", () -> {
            Path dir = Files.createTempDirectory("cli");
            Path grm = dir.resolve("amb.grm");
            Files.writeString(grm, "\"Start Symbol\" = <E>\n<E> ::= <E> '+' <E> | n\n");
            Cli strict = cli.apply(new String[] {"compile", grm.toString()});
            eq(1, strict.code());
            check(strict.err().contains("Shift/reduce"), strict.err());
            eq(0, cli.apply(new String[] {"compile", grm.toString(), "--conflicts", "shift"}).code());
        });
        test("dumpcgt rejects a non-CGT file", () -> {
            Path f = Files.createTempFile("bad", ".cgt");
            Files.writeString(f, "not a table");
            Cli r = cli.apply(new String[] {"dumpcgt", f.toString()});
            eq(1, r.code());
        });
        test("new commands register without changing existing code", () -> {
            Command hello = new Command() {
                public String name() { return "hello"; }
                public String description() { return "Say hello"; }
                public String help() { return "Usage: hello"; }
                public int execute(List<String> args, PrintStream out, PrintStream err) { out.println("hello"); return 0; }
            };
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            CommandRegistry reg = CommandRegistry.withDefaults().register(hello);
            eq(0, new CommandLineRunner(reg, new PrintStream(o), new PrintStream(o)).run("hello"));
            check(o.toString().contains("hello"), o.toString());
            try {
                reg.register(hello);
                throw new AssertionError("duplicate accepted");
            } catch (IllegalArgumentException expected) { /* ok */ }
        });

        System.out.println("Sample grammars (compile with shift-over-reduce, then CGT round trip)");
        Path samples = Path.of("samples");
        if (Files.isDirectory(samples)) {
            try (Stream<Path> files = Files.list(samples)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".grm")).sorted().toList()) {
                    test("sample " + f.getFileName(), () -> {
                        GrammarDefinition d = new MetaLanguageParser().parse(f);
                        CompiledGrammar g = GrammarCompiler.builder()
                                .conflictStrategy(new ShiftOverReduceStrategy()).build().compile(d);
                        CgtSerializationStrategy s = new CgtSerializationStrategy();
                        CompiledGrammar back = s.fromBytes(s.toBytes(g));
                        eq(g.productions(), back.productions());
                        eq(g.lalrStates(), back.lalrStates());
                    });
                }
            }
        }

        System.out.println();
        System.out.println(passed + " passed, " + failures.size() + " failed");
        failures.forEach(f -> System.out.println("  - " + f));
        System.exit(failures.isEmpty() ? 0 : 1);
    }
}
