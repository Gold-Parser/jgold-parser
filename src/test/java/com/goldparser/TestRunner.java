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
import com.goldparser.io.EgtSerializationStrategy;
import com.goldparser.io.JsonSerializationStrategy;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.generator.DfaMinimizer;
import com.goldparser.generator.DfaTables;
import com.goldparser.generator.MinimizingDfaTableBuilder;
import com.goldparser.generator.SubsetConstructionDfaBuilder;
import com.goldparser.grammar.RegexNode;
import com.goldparser.model.DfaState;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.template.GeneratedFile;
import com.goldparser.template.GenerationRequest;
import com.goldparser.template.TemplateEngine;
import com.goldparser.template.TemplateEngineRegistry;
import com.goldparser.template.NameWords;
import com.goldparser.template.TemplateException;
import com.goldparser.template.pebble.CaseConversions;
import com.goldparser.template.pebble.PebbleTemplateEngine;
import com.goldparser.template.pgt.PgtTemplateEngine;
import com.goldparser.template.pgt.PgtToPebbleConverter;
import com.goldparser.visitor.SourceTextVisitor;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        System.setProperty("slf4j.internal.verbosity", "ERROR"); // Pebble logs through SLF4J; no backend is installed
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
            check(r.err().contains("compile") && r.err().contains("dump "), r.err());
        });
        test("unknown command", () -> eq(2, cli.apply(new String[] {"nope"}).code()));
        test("command --help", () -> {
            Cli r = cli.apply(new String[] {"compile", "--help"});
            eq(0, r.code());
            check(r.out().contains("--output"), r.out());
        });
        test("compile then dump", () -> {
            Path dir = Files.createTempDirectory("cli");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            Cli c = cli.apply(new String[] {"compile", grm.toString()});
            eq(0, c.code());
            check(Files.exists(dir.resolve("calc.cgt")), "default output name");
            Cli d = cli.apply(new String[] {"dump", "--print", dir.resolve("calc.cgt").toString()});
            eq(0, d.code());
            check(d.out().contains("<E> ::= <E> '+' <T>") && d.out().contains("LALR states"), d.out());
            check(d.out().startsWith("File: calc.cgt"), d.out());
            check(!cli.apply(new String[] {"dump", "-p", "-n", dir.resolve("calc.cgt").toString()}).out().contains("File:"),
                    "--no-filename");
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
        test("dump rejects a non-CGT file", () -> {
            Path f = Files.createTempFile("bad", ".cgt");
            Files.writeString(f, "not a table");
            Cli r = cli.apply(new String[] {"dump", "-p", f.toString()});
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

        System.out.println("Program templates (.pgt)");
        PgtTemplateEngine pgt = new PgtTemplateEngine();
        java.time.Clock fixed = java.time.Clock.fixed(java.time.Instant.parse("2026-01-02T03:04:05Z"), java.time.ZoneOffset.UTC);
        java.util.function.BiFunction<CompiledGrammar, String, String> render = (g, templateText) -> {
            try {
                Path dir = Files.createTempDirectory("pgt");
                Path t = dir.resolve("t.pgt");
                Files.writeString(t, templateText);
                return pgt.generate(t, GenerationRequest.forFile(g, dir.resolve("out.txt")).withClock(fixed)).content();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        CompiledGrammar named = compile("\"Name\" = 'Calc'\n\"Version\" = '0.01'\n" + CALC);
        CompiledGrammar withGroups = compile("""
                "Name" = 'Groups'
                "Start Symbol" = <S>
                Id = {Letter}+
                Comment Start = '/*'
                Comment End = '*/'
                Comment Line = '//'
                <S> ::= <S> Id | Id
                """);

        test("symbol and rule identifiers", () -> {
            String out = render.apply(calc, "##ID-CASE UPPERCASE\n##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'Symbol'\n"
                    + "##ID-RULE-PREFIX 'Rule'\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n##RULES\n%ID%\n##END-RULES\n");
            List<String> lines = out.lines().toList();
            eq("SYMBOL_EOF", lines.get(0));
            check(lines.contains("SYMBOL_MINUS") && lines.contains("SYMBOL_LPAREN"), "punctuation is spelled out");
            check(lines.contains("RULE_E_PLUS") && lines.contains("RULE_F_LPAREN_RPAREN") && lines.contains("RULE_F_NUMBER"), out);
        });
        test("ID-CASE variants and duplicates get a numeric suffix", () -> {
            CompiledGrammar g = compile("<Add Exp> ::= a");
            String ids = "##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'Symbol'\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n";
            check(render.apply(g, ids).lines().anyMatch(l -> l.equals("Symbol_AddExp")), "proper case");
            check(render.apply(g, "##ID-CASE LOWERCASE\n" + ids).lines().anyMatch(l -> l.equals("symbol_addexp")), "lower case");
            check(render.apply(g, "##ID-CASE NONE\n" + ids).lines().anyMatch(l -> l.equals("Symbol_AddExp") || l.equals("SymbolAddExp")), "none");
            CompiledGrammar dup = compile("<S> ::= x | x y\n<S2> ::= <S>");
            String out = render.apply(dup, "##RULES\n%ID%\n##END-RULES\n");
            check(out.lines().distinct().count() == out.lines().count(), "unique ids: " + out);
        });
        test("padding, delimiter and Count", () -> {
            String out = render.apply(calc, "##DELIMITER ','\n##SYMBOL-TABLE\nN=%Count%\n##SYMBOLS\n[%ID.Padded%|%Value.Padded%]%Delimiter%.\n##END-SYMBOLS\n##END-SYMBOL-TABLE\n");
            List<String> lines = out.lines().toList();
            int n = calc.symbols().size();
            eq("N=" + n, lines.get(0));
            check(lines.get(1).startsWith("[EOF") && lines.get(1).endsWith("| 0],."), lines.get(1));   // default case is "as is"
            check(lines.get(n).endsWith("|" + (n - 1) + "] ."), "last delimiter is blank: " + lines.get(n));
            check(lines.get(1).indexOf('|') == lines.get(2).indexOf('|'), "ids are aligned");
        });
        test("hyphenated variable names are aliases", () -> {
            String out = render.apply(calc, "##DFA-TABLE\n%Initial-State%/%InitialState%\n##END-DFA-TABLE\n");
            eq("0/0", out.trim());
        });
        test("DFA, LALR and char set blocks nest and read their parents", () -> {
            String out = render.apply(calc, "##DFA-TABLE\n##DFA-STATES\n%Index%:%EdgeCount%\n##DFA-EDGES\n  %CharSetIndex%>%Target%\n##END-DFA-EDGES\n##END-DFA-STATES\n##END-DFA-TABLE\n");
            check(out.startsWith("0:"), out);
            long edgeLines = out.lines().filter(l -> l.startsWith("  ")).count();
            eq((long) calc.dfaStates().stream().mapToInt(d -> d.edges().size()).sum(), edgeLines);
            String lalr = render.apply(calc, "##LALR-TABLE\n##LALR-STATES\n##LALR-ACTIONS\n%SymbolIndex% %Action.Name% %Value%\n##END-LALR-ACTIONS\n##END-LALR-STATES\n##END-LALR-TABLE\n");
            check(lalr.contains("Shift") && lalr.contains("Reduce") && lalr.contains("Goto") && lalr.contains("Accept"), lalr);
            String cs = render.apply(calc, "##CHAR-SET-TABLE\n##CHAR-SETS\n##DELIMITER ','\n##RANGE-CHARS '..'\n%CharCount%|%Chars.List%|%Chars.RangeList%|%Chars.XML%\n##END-CHAR-SETS\n##END-CHAR-SET-TABLE\n");
            check(cs.contains("48..57") && cs.contains("0123456789"), cs);
        });
        test("PARAMETERS exposes grammar and output file variables", () -> {
            String out = render.apply(named, "##PARAMETERS\n%Name%|%Version%|%CaseSensitive%|%StartSymbol%|%OutputFile%|%OutputFileBase%|%Generated-Date%\n##END-PARAMETERS\n");
            eq("Calc|0.01|False|10|out.txt|out|2026-01-02 03:04:05", out.trim());
        });
        test("group table and XML export of the grammar", () -> {
            String xml = new String(Files.readAllBytes(Path.of("templates/XML.pgt")), java.nio.charset.StandardCharsets.UTF_8);
            String out = render.apply(withGroups, xml);
            check(out.contains("<SymbolTable Count=\"" + withGroups.symbols().size() + "\">"), "symbol table");
            check(out.contains("<Property Index=\"0\" Name=\"Name\" Value=\"Groups\"/>"), "properties");
            check(out.contains("Name=\"Comment Block\"") && out.contains("Name=\"Comment Line\""), "groups");
            check(out.contains("<ProductionSymbol SymbolIndex="), "production symbols");
        });
        test("template line endings are preserved", () -> {
            eq("a\r\nb\r\n", render.apply(calc, "a\r\nb\r\n"));
            eq("a\nb\n", render.apply(calc, "a\nb"));
        });
        test("every sample template generates cleanly for two grammars", () -> {
            List<String> varNames = List.of("Index", "ID", "Value", "Description", "Count", "Delimiter", "SymbolCount", "SymbolIndex",
                    "NonterminalIndex", "CharCount", "UnicodeIndex", "EdgeCount", "AcceptIndex", "Target", "CharSetIndex",
                    "ActionCount", "Action", "Kind", "Type", "InitialState", "StartSymbol", "OutputFile");
            try (Stream<Path> files = Files.list(Path.of("templates"))) {
                for (Path t : files.filter(p -> p.toString().endsWith(".pgt")).sorted().toList()) {
                    for (CompiledGrammar g : List.of(calc, withGroups)) {
                        Path dir = Files.createTempDirectory("pgt");
                        String out = pgt.generate(t, GenerationRequest.forDirectory(g, dir, "grammar")).content();
                        check(!out.isEmpty(), t.getFileName() + " produced no output");
                        check(out.lines().noneMatch(l -> l.strip().startsWith("##")), t.getFileName() + " leaked a tag line");
                        for (String v : varNames) {
                            check(!out.contains("%" + v + "%") && !out.contains("%" + v + ".Padded%"), t.getFileName() + " left %" + v + "% unresolved");
                        }
                    }
                }
            }
        });
        test("output file name comes from the template extension", () -> {
            Path dir = Files.createTempDirectory("pgt");
            GeneratedFile f = pgt.generate(Path.of("templates/Java_-_Constants_Only.pgt"), GenerationRequest.forDirectory(calc, dir, "calc"));
            eq(dir.resolve("calc.java"), f.path());
        });
        for (String[] bad : new String[][] {
                {"##NOPE\n", "line 1", "Unknown tag"},
                {"x\n##SYMBOLS\nx\n", "line 2", "never closed"},
                {"##SYMBOLS\n##END-RULES\n", "line 2", "does not match"},
                {"##END-SYMBOLS\n", "line 1", "no matching"},
                {"##RULE-SYMBOLS\n##END-RULE-SYMBOLS\n", "line 1", "not allowed at the top level"},
                {"##SYMBOLS\n##RULES\n##END-RULES\n##END-SYMBOLS\n", "line 2", "not allowed inside ##SYMBOLS"},
                {"##NOTES\ntext\n", "line 1", "NOTES"}}) {
            test("template error: " + bad[2], () -> {
                try {
                    render.apply(calc, bad[0]);
                    throw new AssertionError("expected TemplateException");
                } catch (TemplateException e) {
                    check(e.getMessage().contains(bad[1]) && e.getMessage().contains(bad[2]), e.getMessage());
                }
            });
        }
        test("a second engine plugs in through the TemplateEngine interface", () -> {
            TemplateEngine upper = new TemplateEngine() {
                public String name() { return "shout"; }
                public Set<String> templateExtensions() { return Set.of("shout"); }
                public GeneratedFile generate(Path template, GenerationRequest r) throws IOException {
                    return new GeneratedFile(r.resolveOutput("txt"), Files.readString(template).toUpperCase() + r.grammar().properties().name());
                }
            };
            TemplateEngineRegistry reg = TemplateEngineRegistry.withDefaults().register(upper);
            eq(java.util.TreeSet.class, reg.supportedExtensions().getClass());
            check(reg.forTemplate(Path.of("a.SHOUT")).isPresent() && reg.forTemplate(Path.of("a.pgt")).isPresent(), "lookup");
            check(reg.forTemplate(Path.of("a.unknown")).isEmpty(), "unknown");
            try {
                reg.register(upper);
                throw new AssertionError("duplicate accepted");
            } catch (IllegalArgumentException expected) { /* ok */ }
            Path t = Files.createTempFile("x", ".shout");
            Files.writeString(t, "hi ");
            Path dir = Files.createTempDirectory("e");
            GeneratedFile f = reg.forTemplate(t).orElseThrow().generate(t, GenerationRequest.forDirectory(calc, dir, "g"));
            eq("HI " + calc.properties().name(), f.content());
        });

        System.out.println("skeleton command");
        test("skeleton end to end with default output name", () -> {
            Path dir = Files.createTempDirectory("sk");
            Files.writeString(dir.resolve("calc.grm"), CALC);
            eq(0, cli.apply(new String[] {"compile", dir.resolve("calc.grm").toString()}).code());
            Cli r = cli.apply(new String[] {"skeleton", dir.resolve("calc.cgt").toString(), "templates/Java_-_Constants_Only.pgt"});
            eq(0, r.code());
            String generated = Files.readString(dir.resolve("calc.java"));
            check(generated.contains("SYMBOL_NUMBER") && generated.contains("RULE_T_TIMES"), generated);
        });
        test("skeleton reads JSON grammars and honours -o", () -> {
            Path dir = Files.createTempDirectory("sk");
            Path json = dir.resolve("calc.json");
            Files.write(json, new JsonSerializationStrategy().toBytes(calc));
            Path out = dir.resolve("sub.h");
            eq(0, cli.apply(new String[] {"skeleton", json.toString(), "templates/C_-_Defines.pgt", "-o", out.toString()}).code());
            check(Files.readString(out).contains("#define PS_EOF"), "defines");
        });
        test("skeleton accepts --format, --minimize and --gold for a .grm source", () -> {
            Path dir = Files.createTempDirectory("sk");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            Path plain = dir.resolve("plain.java");
            Path gold = dir.resolve("gold.java");
            eq(0, cli.apply(new String[] {"skeleton", grm.toString(), "templates/Java_-_Constants_Only.pgt", "-o", plain.toString()}).code());
            eq(0, cli.apply(new String[] {"skeleton", grm.toString(), "templates/Java_-_Constants_Only.pgt", "-o", gold.toString(),
                    "--gold", "--minimize", "--format", "egt"}).code());
            check(Files.readString(gold).contains("SYMBOL_NUMBER"), "generated through egt");
            check(!Files.readString(plain).equals(Files.readString(gold)), "--gold renumbers the symbols");
            eq(2, cli.apply(new String[] {"skeleton", grm.toString(), "templates/XML.pgt", "--format", "xyz"}).code());
            Path cgt = dir.resolve("calc.cgt");
            eq(0, cli.apply(new String[] {"compile", grm.toString(), "-o", cgt.toString()}).code());
            eq(2, cli.apply(new String[] {"skeleton", cgt.toString(), "templates/XML.pgt", "--gold"}).code());
            String help = cli.apply(new String[] {"skeleton", "--help"}).out();
            check(help.contains("--minimize") && help.contains("--gold") && help.contains("--format"), "help lists the options");
        });
        test("skeleton --list filters the templates directory and writes a Markdown table", () -> {
            Path md = Files.createTempDirectory("sk").resolve("t.md");
            Cli all = cli.apply(new String[] {"skeleton", "--list"});
            eq(0, all.code());
            check(all.out().contains("┌") && all.out().contains("Kessels Engine"), all.out());
            Cli kessels = cli.apply(new String[] {"skeleton", "--language", "c", "--engine", "Kessels Engine",
                    "--system-version", "1.0", "--markdown", md.toString()});
            eq(0, kessels.code());
            check(!kessels.out().contains("Calitha"), kessels.out());
            String table = Files.readString(md);
            check(table.startsWith("| Language | Template |") && table.contains("| --- |") && table.contains("Kessels"), table);
            check(cli.apply(new String[] {"skeleton", "--file", "no-such-template"}).out().contains("No templates match"), "empty");
            eq(1, cli.apply(new String[] {"skeleton", "--list", "--templates-dir", "no-such-dir"}).code());
            eq(2, cli.apply(new String[] {"skeleton", "--list", "calc.grm"}).code());
        });
        test("skeleton compiles a .grm source in memory", () -> {
            Path dir = Files.createTempDirectory("sk");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            eq(0, cli.apply(new String[] {"skeleton", grm.toString(), "templates/Java_-_Constants_Only.pgt"}).code());
            check(Files.readString(dir.resolve("calc.java")).contains("SYMBOL_NUMBER"), "generated");
            check(!Files.exists(dir.resolve("calc.cgt")), "no table file written");
            Path bad = dir.resolve("bad.grm");
            Files.writeString(bad, "Name = {Nope}\n<S> ::= Name\n");
            Cli r = cli.apply(new String[] {"skeleton", bad.toString(), "templates/XML.pgt"});
            eq(1, r.code());
            check(r.err().contains("Undefined set"), r.err());
        });
        test("skeleton usage errors exit 2", () -> {
            Path dir = Files.createTempDirectory("sk");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            eq(2, cli.apply(new String[] {"skeleton"}).code());
            eq(2, cli.apply(new String[] {"skeleton", "only-one"}).code());
            Path txt = dir.resolve("calc.txt");
            Files.writeString(txt, CALC);
            Cli notGrammar = cli.apply(new String[] {"skeleton", txt.toString(), "templates/XML.pgt"});
            eq(2, notGrammar.code());
            check(notGrammar.err().contains(".grm"), notGrammar.err());
            Path cgt = dir.resolve("calc.cgt");
            Files.write(cgt, new CgtSerializationStrategy().toBytes(calc));
            Cli badTemplate = cli.apply(new String[] {"skeleton", cgt.toString(), grm.toString()});
            eq(2, badTemplate.code());
            check(badTemplate.err().contains("pgt"), badTemplate.err());
        });
        test("skeleton failures exit 1 with a message", () -> {
            Path dir = Files.createTempDirectory("sk");
            Path cgt = dir.resolve("calc.cgt");
            Files.write(cgt, new CgtSerializationStrategy().toBytes(calc));
            Cli missing = cli.apply(new String[] {"skeleton", cgt.toString(), dir.resolve("nope.pgt").toString()});
            eq(1, missing.code());
            Path broken = dir.resolve("broken.pgt");
            Files.writeString(broken, "##SYMBOLS\nnever closed\n");
            Cli r = cli.apply(new String[] {"skeleton", cgt.toString(), broken.toString()});
            eq(1, r.code());
            check(r.err().contains("never closed"), r.err());
            check(!Files.exists(dir.resolve("calc.txt")), "no partial output");
        });
        test("skeleton is listed and has help", () -> {
            check(cli.apply(new String[0]).err().contains("skeleton"), "listed");
            Cli h = cli.apply(new String[] {"skeleton", "--help"});
            eq(0, h.code());
            check(h.out().contains(".pgt") && h.out().contains("--output"), h.out());
        });

        System.out.println("Pebble naming filters");
        test("case conversions of a grammar name", () -> {
            String[][] expected = {
                // input,            proper,     pascal,    camel,     kebab,      KEBAB,      snake,      SNAKE
                {"Add Exp",          "Add Exp",  "AddExp",  "addExp",  "add-exp",  "ADD-EXP",  "add_exp",  "ADD_EXP"},
                {"addExp",           "Add Exp",  "AddExp",  "addExp",  "add-exp",  "ADD-EXP",  "add_exp",  "ADD_EXP"},
                {"HTTPServer",       "Http Server", "HttpServer", "httpServer", "http-server", "HTTP-SERVER", "http_server", "HTTP_SERVER"},
                {"snake_case_word",  "Snake Case Word", "SnakeCaseWord", "snakeCaseWord", "snake-case-word", "SNAKE-CASE-WORD", "snake_case_word", "SNAKE_CASE_WORD"},
                {"EOF",              "Eof",      "Eof",     "eof",     "eof",      "EOF",      "eof",      "EOF"},
                {"+",                "Plus",     "Plus",    "plus",    "plus",     "PLUS",     "plus",     "PLUS"},
                {"<=",               "Lteq",     "Lteq",    "lteq",    "lteq",     "LTEQ",     "lteq",     "LTEQ"},
                {"Utf8 Text",        "Utf8 Text", "Utf8Text", "utf8Text", "utf8-text", "UTF8-TEXT", "utf8_text", "UTF8_TEXT"},
            };
            for (String[] row : expected) {
                String in = row[0];
                eq(row[1], CaseConversions.properCase(in));
                eq(row[2], CaseConversions.pascalCase(in));
                eq(row[3], CaseConversions.camelCase(in));
                eq(row[4], CaseConversions.kebabCase(in));
                eq(row[5], CaseConversions.kebabUpperCase(in));
                eq(row[6], CaseConversions.snakeCase(in));
                eq(row[7], CaseConversions.snakeUpperCase(in));
            }
            eq("ADD EXP", CaseConversions.uppercase("Add Exp"));
            eq("add exp", CaseConversions.lowercase("Add Exp"));
            eq(null, CaseConversions.pascalCase(null));
            eq("", CaseConversions.snakeCase("   "));
        });

        CompiledGrammar tiny = compile("\"Name\" = 'Tiny Calc'\n\"Start Symbol\" = <Add Exp>\nNumber = {Digit}+\n<Add Exp> ::= <Add Exp> '+' Number | Number\n");
        PebbleTemplateEngine pebbleEngine = new PebbleTemplateEngine();
        java.util.function.BiFunction<String, String, String> pebble = (fileName, text) -> {
            try {
                Path dir = Files.createTempDirectory("peb");
                Path t = dir.resolve(fileName);
                Files.writeString(t, text);
                return pebbleEngine.generate(t, GenerationRequest.forDirectory(tiny, dir, "tiny").withClock(fixed)).content();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        test("all nine filters work in a Pebble template", () -> {
            String out = pebble.apply("t.txt.peb", "{{ grammar.name | ProperCase }}|{{ grammar.name | Uppercase }}|{{ grammar.name | Lowercase }}|"
                    + "{{ grammar.name | PascalCase }}|{{ grammar.name | CamelCase }}|{{ grammar.name | KebabCase }}|"
                    + "{{ grammar.name | KebabUpperCase }}|{{ grammar.name | SnakeCase }}|{{ grammar.name | SnakeUpperCase }}|{{ \"a<b\" | XmlEscape }}");
            eq("Tiny Calc|TINY CALC|tiny calc|TinyCalc|tinyCalc|tiny-calc|TINY-CALC|tiny_calc|TINY_CALC|a&lt;b", out);
        });
        test("filters apply to every element of a list", () -> {
            eq("Add_Exp-Plus-Number", pebble.apply("t.peb", "{{ rules[0].idParts | PascalCase | join(\"-\") | replace({\"AddExp\": \"Add_Exp\"}) }}"));
            eq("ADDEXP_PLUS_NUMBER", pebble.apply("t.peb", "{{ rules[0].idParts | PascalCase | Uppercase | join(\"_\") }}"));
        });

        System.out.println("Pebble engine");
        test("generates code from the grammar model", () -> {
            String out = pebble.apply("t.java.peb", "class {{ grammar.name | PascalCase }} {\n{% for s in symbols %}\n  int {{ s.name | SnakeUpperCase }} = {{ s.index }};\n{% endfor %}\n}\n");
            check(out.startsWith("class TinyCalc {\n  int EOF = 0;\n  int ERROR = 1;\n"), out);
            check(out.contains("int PLUS = ") && out.contains("int ADD_EXP = "), out);
            check(out.endsWith("}\n"), out);
        });
        test("model: rules, groups, tables and output variables", () -> {
            eq("Add Exp -> Add Exp + Number", pebble.apply("t.peb", "{% for r in rules %}{% if r.index == 0 %}{{ r.head.name }} -> {% for s in r.symbols %}{{ s.name }}{{ loop.last ? \"\" : \" \" }}{% endfor %}{% endif %}{% endfor %}"));
            eq("Tiny Calc|Add Exp|2|1", pebble.apply("t.peb", "{{ grammar.name }}|{{ grammar.startSymbolName }}|{{ rules | length }}|{{ rules[1].terminals | length }}"));
            eq("6|0|1", pebble.apply("t.peb", "{{ symbols | length }}|{{ grammar.initialDfaState }}|{{ dfaStates[0].edges | length > 0 ? 1 : 0 }}"));
        });
        test("output file name and extension come from the template name", () -> {
            Path dir = Files.createTempDirectory("peb");
            Path t = dir.resolve("Constants.java.peb");
            Files.writeString(t, "{{ output.file }}");
            GeneratedFile f = pebbleEngine.generate(t, GenerationRequest.forDirectory(tiny, dir, "tiny"));
            eq(dir.resolve("tiny.java"), f.path());
            eq("tiny.java", f.content());
            Path plain = dir.resolve("notes.peb");
            Files.writeString(plain, "x");
            eq(dir.resolve("tiny.txt"), pebbleEngine.generate(plain, GenerationRequest.forDirectory(tiny, dir, "tiny")).path());
        });
        test("output is not HTML-escaped", () -> {
            eq("<b> & \"q\" 'x'", pebble.apply("t.peb", "<b> & \"q\" 'x'{{ \"\" }}"));
            eq("a<b&c", pebble.apply("t.peb", "{{ \"a<b&c\" }}"));
        });
        test("mistakes fail with the template name and line", () -> {
            try {
                pebble.apply("broken.peb", "ok\n{{ nosuchvariable.x }}\n");
                throw new AssertionError("expected TemplateException");
            } catch (TemplateException e) {
                check(e.getMessage().startsWith("broken.peb:") && e.getMessage().contains("nosuchvariable"), e.getMessage());
            }
        });

        System.out.println("PGT to Pebble conversion");
        PgtToPebbleConverter converter = new PgtToPebbleConverter();
        java.util.function.Function<String, PgtToPebbleConverter.Result> convert = t -> converter.convert(t, "t.pgt");
        test("loops, variables and delimiters", () -> {
            String out = convert.apply("##FILE-EXTENSION java\n##DELIMITER ','\n##SYMBOLS\n  %Name%%Delimiter%\n##END-SYMBOLS\n").template();
            check(out.contains("{% for symbol in symbols %}") && out.contains("{% endfor %}"), out);
            check(out.contains("{% set delimiter = \",\" %}") && out.contains("{{ symbol.name }}{{ loop.last ? \" \" : delimiter }}"), out);
            eq("java", convert.apply("##FILE-EXTENSION .java\n").outputExtension());
            eq("txt", convert.apply("text\n").outputExtension());
        });
        test("ID settings become filters, prefixes and separators", () -> {
            String out = convert.apply("##ID-CASE UPPERCASE\n##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'Symbol'\n##ID-RULE-PREFIX 'Rule'\n"
                    + "##SYMBOLS\n%ID%\n##END-SYMBOLS\n##RULES\n%ID%\n##END-RULES\n").template();
            check(out.contains("{% set idSymbolPrefix = \"Symbol\" %}") && out.contains("{% set idSeparator = \"_\" %}"), out);
            check(out.contains("(idSymbolPrefix | Uppercase) ~ idSeparator ~ (symbol.identifier | Uppercase) ~ (symbol.idOrdinal > 1 ? symbol.idOrdinal : \"\")"), out);
            check(out.contains("(idRulePrefix | Uppercase) ~ idSeparator ~ (rule.idParts | Uppercase | join(idSeparator)) ~ (rule.idOrdinal > 1 ? rule.idOrdinal : \"\")"), out);
        });
        test("header fields become @field comments", () -> {
            String out = convert.apply("##TEMPLATE-NAME 'C - All'\n##LANGUAGE 'C'\n##ENGINE-NAME 'None'\n##AUTHOR 'A, and B'\n"
                    + "##FILE-EXTENSION 'c'\n##NOTES\nLine one.\n(Line two.)\n##END-NOTES\n").template();
            check(out.startsWith("{# @template-name: C - All #}\n{# @language: C #}\n{# @engine-name: None #}\n"
                    + "{# @author: A, and B #}\n{# @file-extension: c #}\n{# @notes: Line one. #}\n{# @notes: (Line two.) #}\n"), out);
        });
        test("identifier settings of the template head become @id-* fields that --info shows", () -> {
            String out = convert.apply("##TEMPLATE-NAME 'T'\n##ID-CASE Uppercase\n##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'PS'\n"
                    + "##ID-RULE-PREFIX ''\nline\n").template();
            check(out.contains("{# @id-case: UPPER #}") && out.contains("{# @id-separator: _ #}")
                    && out.contains("{# @symbol-prefix: PS #}") && out.contains("{# @rule-prefix:  #}"), out);
            String info = com.goldparser.template.pebble.PebbleTemplateInfo.describe(out);
            check(info.contains("ID case        : UPPER") && info.contains("ID separator   : '_'")
                    && info.contains("Symbol prefix  : 'PS'") && info.contains("Rule prefix    : ''"), info);
        });
        test("settings read before the template sets them get their default", () -> {
            String out = convert.apply("##SYMBOLS\n%ID%%Delimiter%\n##END-SYMBOLS\n").template();
            check(out.contains("{% set delimiter = \"\" %}") || !out.contains("loop.last"), out);
        });
        test("text that Pebble would misread is escaped", () -> {
            String text = "a {{ b }} {%%} {# d #} {x} {{{ y\n";   // %% is one literal percent sign
            String generated = pebble.apply("t.peb", convert.apply(text).template());
            eq("a {{ b }} {%} {# d #} {x} {{{ y\n", generated);
            eq(render.apply(calc, text), generated);
            eq("{Calc}\n", render.apply(named, "##PARAMETERS\n{%Name%}\n##END-PARAMETERS\n"));
            eq("{Tiny Calc}\n", pebble.apply("t.peb", convert.apply("##PARAMETERS\n{%Name%}\n##END-PARAMETERS\n").template()));
        });
        test("padding is converted without warnings", () -> {
            PgtToPebbleConverter.Result r = convert.apply("##ID-SEPARATOR '_'\n##SYMBOLS\n%ID.Padded% = %Value.Padded% %Group.Padded%\n##END-SYMBOLS\n"
                    + "##RULES\n%ID.Padded%\n##END-RULES\n");
            eq(0, r.warnings().size());
            check(r.template().contains("~ symbol.idPadding }}")
                    && r.template().contains("{{ symbol.paddedIndex }}") && r.template().contains("symbol.paddedGroup")
                    && r.template().contains("rule.idPaddings[idSeparator | length]"), r.template());
        });
        test("malformed program templates are reported", () -> {
            try {
                convert.apply("##SYMBOLS\nnever closed\n");
                throw new AssertionError("expected TemplateException");
            } catch (TemplateException e) {
                check(e.getMessage().contains("never closed"), e.getMessage());
            }
        });
        test("every sample template converts to a Pebble template with identical output", () -> {
            CompiledGrammar simple = GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                    .build().compile(new MetaLanguageParser().parse(Path.of("samples/Simple.grm")));
            List<CompiledGrammar> grammars = List.of(calc, withGroups, simple);   // Simple repeats rule names
            int compared = 0;
            try (Stream<Path> files = Files.list(Path.of("templates"))) {
                for (Path t : files.filter(p -> p.toString().endsWith(".pgt")).sorted().toList()) {
                    PgtToPebbleConverter.Result r = converter.convert(
                            com.goldparser.template.TemplateFiles.readText(t), t.getFileName().toString());
                    Path dir = Files.createTempDirectory("eq");
                    Path converted = dir.resolve("T." + r.outputExtension() + ".peb");
                    Files.writeString(converted, r.template());
                    for (CompiledGrammar g : grammars) {
                        GenerationRequest req = GenerationRequest.forFile(g, dir.resolve("out." + r.outputExtension())).withClock(fixed);
                        // horizontal whitespace is ignored
                        String expected = pgt.generate(t, req).content().replace("\r\n", "\n").replaceAll("[ \t]+", "");
                        String actual = pebbleEngine.generate(converted, req).content().replace("\r\n", "\n").replaceAll("[ \t]+", "");
                        eq(expected, actual);
                        compared++;
                    }
                }
            }
            eq(45, compared);
        });
        test("unpadded templates match exactly, line endings included", () -> {
            Path dir = Files.createTempDirectory("eq");
            Path pgtFile = dir.resolve("t.pgt");
            Files.writeString(pgtFile, "##FILE-EXTENSION h\r\n##DELIMITER ','\r\n##ID-CASE UPPERCASE\r\n##ID-SYMBOL-PREFIX 'S_'\r\n"
                    + "enum {\r\n##SYMBOLS\r\n  %ID% = %Value%%Delimiter% // %Description%\r\n##END-SYMBOLS\r\n};\r\n");
            PgtToPebbleConverter.Result r = converter.convert(Files.readString(pgtFile), "t.pgt");
            Path pebFile = dir.resolve("t.h.peb");
            Files.writeString(pebFile, r.template());
            GenerationRequest req = GenerationRequest.forFile(calc, dir.resolve("out.h")).withClock(fixed);
            eq(pgt.generate(pgtFile, req).content(), pebbleEngine.generate(pebFile, req).content());
        });
        test("Pebble templates are found by the default registry", () -> {
            TemplateEngineRegistry reg = TemplateEngineRegistry.withDefaults();
            check(reg.forTemplate(Path.of("A.java.peb")).isPresent() && reg.forTemplate(Path.of("A.pebble")).isPresent(), "peb and pebble");
            eq(Set.of("peb", "pebble", "pgt"), reg.supportedExtensions());
        });

        System.out.println("pgt2pebble command");
        test("pgt2pebble then skeleton with the converted template", () -> {
            Path dir = Files.createTempDirectory("p2p");
            Path template = dir.resolve("Consts.pgt");
            Files.copy(Path.of("templates/Java_-_Constants_Only.pgt"), template);
            Cli c = cli.apply(new String[] {"pgt2pebble", template.toString()});
            eq(0, c.code());
            Path converted = dir.resolve("Consts.java.peb");
            check(Files.exists(converted), "default name is <template>.<extension>.peb");
            Path cgt = dir.resolve("calc.cgt");
            Files.write(cgt, new CgtSerializationStrategy().toBytes(calc));
            eq(0, cli.apply(new String[] {"skeleton", cgt.toString(), converted.toString()}).code());
            String viaPebble = Files.readString(dir.resolve("calc.java"));
            eq(0, cli.apply(new String[] {"skeleton", cgt.toString(), template.toString(), "-o", dir.resolve("viaPgt.java").toString()}).code());
            eq(Files.readString(dir.resolve("viaPgt.java")).replaceAll("[ \t]+", ""), viaPebble.replaceAll("[ \t]+", ""));
            check(viaPebble.contains("SYMBOL_NUMBER"), viaPebble);
        });
        test("pgt2pebble honours -o and reports problems", () -> {
            Path dir = Files.createTempDirectory("p2p");
            Cli ok = cli.apply(new String[] {"pgt2pebble", "templates/C_-_Defines.pgt", "-o", dir.resolve("x.peb").toString()});
            eq(0, ok.code());
            check(Files.exists(dir.resolve("x.peb")), "-o");
            eq(2, cli.apply(new String[] {"pgt2pebble"}).code());
            eq(2, cli.apply(new String[] {"pgt2pebble", "a", "b"}).code());
            eq(1, cli.apply(new String[] {"pgt2pebble", dir.resolve("missing.pgt").toString()}).code());
            Path broken = dir.resolve("broken.pgt");
            Files.writeString(broken, "##NOPE\n");
            Cli bad = cli.apply(new String[] {"pgt2pebble", broken.toString()});
            eq(1, bad.code());
            check(bad.err().contains("Unknown tag"), bad.err());
        });
        test("pgt2pebble is listed and has help", () -> {
            check(cli.apply(new String[0]).err().matches("(?s).*\\n  pgt2pebble +Convert a GOLD program template \\(\\.pgt\\) to a Pebble template\\R.*"), cli.apply(new String[0]).err());
            Cli h = cli.apply(new String[] {"pgt2pebble", "--help"});
            eq(0, h.code());
            check(h.out().contains(".peb") && h.out().contains("--output"), h.out());
        });

        System.out.println("EGT files");
        EgtSerializationStrategy egt = new EgtSerializationStrategy(fixed);
        /** Encodes an EGT record independently of the production code: 'M', entry count, a byte entry for the type. */
        java.util.function.BiFunction<Character, Object[], byte[]> egtRecord = (type, entries) -> {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            b.write('M');
            b.write((entries.length + 1) & 0xFF);
            b.write(((entries.length + 1) >> 8) & 0xFF);
            b.write('b');
            b.write(type);
            for (Object e : entries) {
                if (e == null) {
                    b.write('E');
                } else if (e instanceof Boolean) {
                    b.write('B');
                    b.write((Boolean) e ? 1 : 0);
                } else if (e instanceof Integer) {
                    b.write('I');
                    b.write((Integer) e & 0xFF);
                    b.write(((Integer) e >> 8) & 0xFF);
                } else {
                    b.write('S');
                    b.writeBytes(((String) e + "\0").getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
                }
            }
            return b.toByteArray();
        };
        java.util.function.Function<List<byte[]>, byte[]> egtFile = records -> {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            b.writeBytes("GOLD Parser Tables/v5.0\0".getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
            records.forEach(b::writeBytes);
            return b.toByteArray();
        };
        // <S> ::= 'a' with a comment group, laid out the way GOLD Builder writes it (no start-symbol or
        // case-sensitivity record, a plane-1 character set, generated-by properties).
        List<byte[]> handBuilt = new ArrayList<>(List.of(
                egtRecord.apply('p', new Object[] {0, "Name", "Tiny"}),
                egtRecord.apply('p', new Object[] {1, "Version", "1.0"}),
                egtRecord.apply('p', new Object[] {2, "Author", "Someone"}),
                egtRecord.apply('p', new Object[] {3, "About", "Hand built"}),
                egtRecord.apply('p', new Object[] {4, "Character Set", "Unicode"}),
                egtRecord.apply('p', new Object[] {5, "Character Mapping", "Windows-1252"}),
                egtRecord.apply('p', new Object[] {7, "Generated By", "GOLD Parser Builder 5.2"}),
                egtRecord.apply('p', new Object[] {6, "Generated Date", "2020-01-02 03:04:05"}),
                egtRecord.apply('t', new Object[] {8, 3, 1, 3, 3, 1}),
                egtRecord.apply('c', new Object[] {0, 0, 1, null, 97, 97}),
                egtRecord.apply('c', new Object[] {1, 0, 2, null, 9, 13, 32, 32}),
                egtRecord.apply('c', new Object[] {2, 1, 1, null, 0, 100}),          // plane 1
                egtRecord.apply('S', new Object[] {0, "EOF", 3}),
                egtRecord.apply('S', new Object[] {1, "Error", 7}),
                egtRecord.apply('S', new Object[] {2, "a", 1}),
                egtRecord.apply('S', new Object[] {3, "Whitespace", 2}),
                egtRecord.apply('S', new Object[] {4, "S", 0}),
                egtRecord.apply('S', new Object[] {5, "Comment", 2}),
                egtRecord.apply('S', new Object[] {6, "Comment Start", 4}),
                egtRecord.apply('S', new Object[] {7, "Comment End", 5}),
                egtRecord.apply('g', new Object[] {0, "Comment Block", 5, 6, 7, 1, 1, null, 1, 0}),
                egtRecord.apply('R', new Object[] {0, 4, null, 2}),
                egtRecord.apply('I', new Object[] {0, 0}),
                egtRecord.apply('D', new Object[] {0, false, 0, null, 0, 1, null, 1, 2, null, 2, 1, null}),
                egtRecord.apply('D', new Object[] {1, true, 2, null}),
                egtRecord.apply('D', new Object[] {2, true, 3, null, 1, 2, null}),
                egtRecord.apply('L', new Object[] {0, null, 2, 1, 2, null, 4, 3, 1, null}),
                egtRecord.apply('L', new Object[] {1, null, 0, 4, 0, null}),
                egtRecord.apply('L', new Object[] {2, null, 0, 2, 0, null})));
        test("reads a file laid out the way GOLD Builder writes it", () -> {
            CompiledGrammar g = egt.fromBytes(egtFile.apply(handBuilt));
            eq("Tiny", g.properties().name());
            eq("Hand built", g.properties().about());
            check(!g.properties().caseSensitive(), "no Case Sensitive property means the GOLD default, insensitive");
            eq(8, g.symbols().size());
            eq("S", g.symbol(g.startSymbolIndex()).name());   // derived: goto from state 0 leads to the accepting state
            eq(1, g.groups().size());
            eq("Comment Block", g.groups().get(0).name());
            eq(List.of(0), g.groups().get(0).nesting());
            check(g.charSet(2).isEmpty(), "plane-1 sets load as empty");
            check(g.charSet(1).contains(' ') && g.charSet(1).contains('\n') && !g.charSet(1).contains('a'), "charset ranges");
            check(new LalrParser(g).parse("  a ").isAccepted(), "the loaded tables parse");
            check(!new LalrParser(g).parse("a a").isAccepted(), "and reject");
        });
        test("properties include everything stored in the file, in file order", () -> {
            Map<String, String> props = egt.readProperties(new java.io.ByteArrayInputStream(egtFile.apply(handBuilt)));
            eq(List.of("Name", "Version", "Author", "About", "Character Set", "Character Mapping", "Generated By", "Generated Date"),
                    new ArrayList<>(props.keySet()));
            eq("GOLD Parser Builder 5.2", props.get("Generated By"));
        });
        test("EGT round trip is identical (calc, groups, case sensitivity)", () -> {
            eq(calc, egt.fromBytes(egt.toBytes(calc)));
            eq(withGroups, egt.fromBytes(egt.toBytes(withGroups)));
            CompiledGrammar sensitive = compile("\"Case Sensitive\" = True\n<S> ::= 'a'");
            check(egt.fromBytes(egt.toBytes(sensitive)).properties().caseSensitive(), "Case Sensitive survives");
            check(!egt.fromBytes(egt.toBytes(calc)).properties().caseSensitive(), "and so does False");
        });
        test("file starts with the v5.0 header; properties come first, stamped with the clock", () -> {
            byte[] bytes = egt.toBytes(calc);
            eq("GOLD Parser Tables/v5.0", new String(bytes, 0, 46, java.nio.charset.StandardCharsets.UTF_16LE));
            eq(0, bytes[46] | bytes[47]);                 // the null terminator
            eq((int) 'M', bytes[48] & 0xFF);              // first record: marker, 16-bit count, byte entry, type letter
            eq((int) 'b', bytes[51] & 0xFF);
            eq((int) 'p', bytes[52] & 0xFF);
            Map<String, String> props = egt.readProperties(new java.io.ByteArrayInputStream(bytes));
            eq("2026-01-02 03:04:05", props.get("Generated Date"));
            eq("gold-parser-generator", props.get("Generated By"));
            eq("Unicode", props.get("Character Set"));
        });
        test("the header without the 'v' is accepted too", () -> {
            byte[] bytes = egtFile.apply(handBuilt);
            byte[] noV = new byte[bytes.length - 2];
            System.arraycopy("GOLD Parser Tables/5.0\0".getBytes(java.nio.charset.StandardCharsets.UTF_16LE), 0, noV, 0, 44);
            System.arraycopy(bytes, 46, noV, 44, bytes.length - 46);
            eq("Tiny", egt.fromBytes(noV).properties().name());
        });
        test("damaged files are reported, not misread", () -> {
            byte[] good = egtFile.apply(handBuilt);
            java.util.function.Consumer<byte[]> rejected = bytes -> {
                try {
                    egt.fromBytes(bytes);
                    throw new AssertionError("expected a failure");
                } catch (java.io.UncheckedIOException e) {
                    check(e.getCause().getMessage() != null, "has a message");
                }
            };
            rejected.accept(new CgtSerializationStrategy().toBytes(calc));                       // wrong header
            rejected.accept(java.util.Arrays.copyOf(good, good.length - 7));                     // truncated
            List<byte[]> noCounts = new ArrayList<>(handBuilt);
            noCounts.remove(8);
            rejected.accept(egtFile.apply(noCounts));                                            // no table counts
            List<byte[]> missing = new ArrayList<>(handBuilt);
            missing.remove(14);                                                                  // a declared symbol is absent
            rejected.accept(egtFile.apply(missing));
            List<byte[]> unknown = new ArrayList<>(handBuilt);
            unknown.add(egtRecord.apply('Z', new Object[] {1}));
            rejected.accept(egtFile.apply(unknown));                                             // unknown record type
        });
        test("groups without a container or end symbol cannot be written as EGT", () -> {
            CompiledGrammar broken = CompiledGrammar.builder().properties(calc.properties()).symbols(calc.symbols())
                    .charSets(calc.charSets()).productions(calc.productions()).dfaStates(calc.dfaStates())
                    .lalrStates(calc.lalrStates()).startSymbol(calc.startSymbolIndex())
                    .groups(List.of(new com.goldparser.model.LexicalGroup("G", -1, 2, -1,
                            com.goldparser.model.AdvanceMode.CHARACTER, com.goldparser.model.EndingMode.OPEN, List.of())))
                    .build();
            try {
                egt.toBytes(broken);
                throw new AssertionError("expected IllegalArgumentException");
            } catch (IllegalArgumentException e) {
                check(e.getMessage().contains("Group 'G'") && e.getMessage().contains("EGT requires"), e.getMessage());
            }
        });
        test("registry handles .egt and lists the formats", () -> {
            SerializationRegistry reg = SerializationRegistry.withDefaults();
            eq(List.of("cgt", "egt", "json"), new ArrayList<>(reg.supportedExtensions()));
            Path dir = Files.createTempDirectory("egt");
            reg.save(withGroups, dir.resolve("g.egt"));
            eq(withGroups, reg.load(dir.resolve("g.egt")));
        });
        test("every sample grammar survives an EGT round trip unchanged", () -> {
            try (Stream<Path> files = Files.list(Path.of("samples"))) {
                for (Path f : files.filter(p -> p.toString().endsWith(".grm")).sorted().toList()) {
                    CompiledGrammar g = GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                            .build().compile(new MetaLanguageParser().parse(f));
                    eq(g, egt.fromBytes(egt.toBytes(g)));
                }
            }
        });

        System.out.println("compile to EGT and dump");
        test("compile writes an .egt by extension, by --format, and keeps .cgt as the default", () -> {
            Path dir = Files.createTempDirectory("c2e");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            eq(0, cli.apply(new String[] {"compile", grm.toString(), "-o", dir.resolve("a.egt").toString()}).code());
            eq(0, cli.apply(new String[] {"compile", grm.toString(), "--format", "egt"}).code());
            eq(0, cli.apply(new String[] {"compile", grm.toString(), "--format=json"}).code());
            eq(0, cli.apply(new String[] {"compile", grm.toString(), "-o", dir.resolve("b.bin").toString(), "--format", "egt"}).code());
            eq(0, cli.apply(new String[] {"compile", grm.toString()}).code());
            for (String name : List.of("a.egt", "calc.egt", "b.bin")) {
                eq(egt.fromBytes(Files.readAllBytes(dir.resolve(name))).productions(),
                        egt.fromBytes(Files.readAllBytes(dir.resolve("a.egt"))).productions());
            }
            check(Files.exists(dir.resolve("calc.json")) && Files.exists(dir.resolve("calc.cgt")), "json and the cgt default");
            eq(calc.productions(), new CgtSerializationStrategy().fromBytes(Files.readAllBytes(dir.resolve("calc.cgt"))).productions());
        });
        test("compile rejects an unknown format or an extension it cannot interpret (exit 2)", () -> {
            Path dir = Files.createTempDirectory("c2e");
            Path grm = dir.resolve("calc.grm");
            Files.writeString(grm, CALC);
            Cli badExt = cli.apply(new String[] {"compile", grm.toString(), "-o", dir.resolve("x.bin").toString()});
            eq(2, badExt.code());
            check(badExt.err().contains("--format"), badExt.err());
            Cli noExt = cli.apply(new String[] {"compile", grm.toString(), "-o", dir.resolve("noextension").toString()});
            eq(2, noExt.code());
            Cli badFormat = cli.apply(new String[] {"compile", grm.toString(), "--format", "xml"});
            eq(2, badFormat.code());
            check(badFormat.err().contains("cgt, egt, json"), badFormat.err());
            check(!Files.exists(dir.resolve("x.bin")) && !Files.exists(dir.resolve("calc.cgt")), "nothing written");
        });
        test("dump prints the stored properties and the grammar tables of an .egt", () -> {
            Path dir = Files.createTempDirectory("dump");
            Path file = dir.resolve("hand.egt");
            Files.write(file, egtFile.apply(handBuilt));
            Cli r = cli.apply(new String[] {"dump", "-p", "-n", file.toString()});
            eq(0, r.code());
            check(r.out().startsWith("EGT properties (8)"), r.out());
            check(r.out().contains("Generated By") && r.out().contains("GOLD Parser Builder 5.2"), r.out());
            check(r.out().contains("<S> ::= a") && r.out().contains("Start symbol:   <S>"), r.out());
            check(r.out().contains("Comment Block: start") && r.out().contains("LALR states (3)"), r.out());
            Path out = dir.resolve("dump.txt");
            eq(0, cli.apply(new String[] {"dump", "-n", file.toString(), "--out=" + out}).code());
            eq(r.out(), Files.readString(out));
            Cli both = cli.apply(new String[] {"dump", "-p", "-n", "-o", out.toString(), file.toString()});
            eq(r.out(), both.out());
            Path implicit = Path.of(file.getFileName() + ".txt");
            try {
                eq(0, cli.apply(new String[] {"dump", file.toString()}).code());
                check(Files.readString(implicit).startsWith("File: hand.egt"), "default output file name");
            } finally {
                Files.deleteIfExists(implicit);
            }
        });
        test("dump rejects a file that is not what its extension says, a missing file and a wrong extension", () -> {
            Path dir = Files.createTempDirectory("dump");
            Path e = dir.resolve("calc.egt");
            Path c = dir.resolve("calc.cgt");
            Files.write(e, egt.toBytes(calc));
            Files.write(c, new CgtSerializationStrategy().toBytes(calc));
            Path asEgt = dir.resolve("cgt-as.egt");
            Path asCgt = dir.resolve("egt-as.cgt");
            Files.copy(c, asEgt);
            Files.copy(e, asCgt);
            Cli a = cli.apply(new String[] {"dump", "-p", asEgt.toString()});
            eq(1, a.code());
            check(a.err().contains("Not an EGT"), a.err());
            Cli b = cli.apply(new String[] {"dump", "-p", asCgt.toString()});
            eq(1, b.code());
            check(b.err().contains("CGT"), b.err());
            eq(1, cli.apply(new String[] {"dump", "-p", dir.resolve("none.egt").toString()}).code());
            eq(2, cli.apply(new String[] {"dump"}).code());
            eq(2, cli.apply(new String[] {"dump", "-p", dir.resolve("calc.txt").toString()}).code());
            check(cli.apply(new String[] {"dump", "-p", e.toString()}).out().contains("<E> ::= <E> '+' <T>"), "egt dump");
        });
        test("skeleton reads an .egt grammar", () -> {
            Path dir = Files.createTempDirectory("sk");
            Path e = dir.resolve("calc.egt");
            Files.write(e, egt.toBytes(calc));
            eq(0, cli.apply(new String[] {"skeleton", e.toString(), "templates/Java_-_Constants_Only.pgt"}).code());
            check(Files.readString(dir.resolve("calc.java")).contains("SYMBOL_NUMBER"), "generated from the egt");
        });
        test("usage lists dump and the new compile description; help texts", () -> {
            String usage = cli.apply(new String[0]).err();
            check(usage.matches("(?s).*\\n  compile +Compile a GOLD \\.grm grammar to a \\.cgt\\|\\.egt file\\R.*"), usage);
            check(usage.matches("(?s).*\\n  dump +Dump a CGT\\|EGT file to human-readable text\\R.*"), usage);
            Cli h = cli.apply(new String[] {"dump", "/?"});
            eq(0, h.code());
            check(h.out().contains("--no-filename") && h.out().contains("--print") && h.out().contains("--out <filename>"), h.out());
            check(cli.apply(new String[] {"compile", "--help"}).out().contains("--format"), "compile help");
            check(usage.matches("(?s).*\\n  compile-all +Compile every .*"), usage);
        });

        System.out.println("GOLD identifier rules (from ProgramTemplate.cs)");
        test("NameWords.identifier follows GOLD's ToIdentifier", () -> {
            eq("AddExp", NameWords.identifier("Add Exp", false));
            eq("LtEq", NameWords.identifier("<=", false));
            eq("Plus", NameWords.identifier("+", false));
            eq("LParen", NameWords.identifier("(", false));
            eq("BlockMinusStart", NameWords.identifier("Block-Start", false));
            eq("BlockStart", NameWords.identifier("Block-Start", true));          // rule heads drop hyphens
            eq("_x1", NameWords.identifier("_x1", false));                        // underscore is an identifier character
            eq("Dollarvalue", NameWords.identifier("$value", false));             // a leading symbol is spelled out
            eq("aPercentb", NameWords.identifier("a%b", false));
            eq("caf\u00e9", NameWords.identifier("caf\u00e9", false));            // other characters stand for themselves
            eq("Id", NameWords.identifier("  Id  ", false));
            eq("", NameWords.identifier("   ", false));
            eq("Apost", NameWords.charName('\''));
            eq("Accent", NameWords.charName('`'));
            eq("RBracket", NameWords.charName(']'));
            eq("x", NameWords.charName('x'));
        });
        CompiledGrammar punct = compile("\"Start Symbol\" = <S>\nId = {Letter}+\n"
                + "<S> ::= Id '<=' Id | '(' <S> ')' | Id 'Block-Start'\n");
        String idTemplate = "##ID-SEPARATOR '_'\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n##RULES\n%ID%\n##END-RULES\n";
        test("ID-CASE: as is (the default), upper, lower, proper, pascal and camel", () -> {
            List<String> asIs = render.apply(punct, idTemplate).lines().toList();
            check(asIs.containsAll(List.of("EOF", "Error", "Id", "LtEq", "LParen", "RParen", "BlockMinusStart", "S")), asIs.toString());
            check(asIs.containsAll(List.of("S_Id_LtEq_Id", "S_LParen_RParen", "S_Id_BlockMinusStart")), asIs.toString());
            List<String> upper = render.apply(punct, "##ID-CASE UPPERCASE\n" + idTemplate).lines().toList();
            check(upper.contains("LTEQ") && upper.contains("S_ID_LTEQ_ID") && upper.contains("BLOCKMINUSSTART"), upper.toString());
            List<String> lower = render.apply(punct, "##ID-CASE LOWERCASE\n" + idTemplate).lines().toList();
            check(lower.contains("lteq") && lower.contains("s_id_lteq_id"), lower.toString());
            // The case is applied after spaces are gone, so there are no word boundaries: first letter up, rest down.
            for (String name : List.of("PROPERCASE", "Propercase", "PascalCase")) {
                List<String> proper = render.apply(punct, "##ID-CASE " + name + "\n" + idTemplate).lines().toList();
                check(proper.contains("Lteq") && proper.contains("Blockminusstart") && proper.contains("S_Id_Lteq_Id"), name + ": " + proper);
            }
            List<String> camel = render.apply(punct, "##ID-CASE CamelCase\n" + idTemplate).lines().toList();
            check(camel.contains("lteq") && camel.contains("s_id_lteq_id"), "camel case is all lower case here: " + camel);
            eq(asIs, render.apply(punct, "##ID-CASE None\n" + idTemplate).lines().toList());
            eq(asIs, render.apply(punct, "##ID-CASE ''\n" + idTemplate).lines().toList());
            eq(render.apply(calc, "##SYMBOLS\n%ID%\n##END-SYMBOLS\n"), render.apply(calc, "##ID-CASE AsIs\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n"));
        });
        test("the case also applies to the prefix, which is followed by the separator", () -> {
            List<String> ids = render.apply(punct, "##ID-CASE PROPERCASE\n##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'SYM'\n"
                    + "##ID-RULE-PREFIX 'rule x'\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n##RULES\n%ID%\n##END-RULES\n").lines().toList();
            check(ids.contains("Sym_Eof") && ids.contains("Sym_Lteq"), ids.toString());
            check(ids.contains("Rulex_S_Id_Lteq_Id"), "spaces vanish from the prefix too: " + ids);
        });
        CompiledGrammar clash = compile("\"Start Symbol\" = <S>\n<S> ::= <Item> | <ITEM>\n<Item> ::= a\n<ITEM> ::= b\n");
        test("duplicate names get a number with no separator, ignoring case", () -> {
            List<String> symbols = render.apply(clash, "##ID-SEPARATOR '_'\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n").lines().toList();
            check(symbols.contains("Item") && symbols.contains("ITEM2") && !symbols.contains("ITEM"), symbols.toString());
            List<String> rules = render.apply(clash, "##ID-SEPARATOR '_'\n##RULES\n%ID%\n##END-RULES\n").lines().toList();
            eq(List.of("S", "S2", "Item_a", "ITEM_b"), rules);
        });
        test("ID-USE-RULE-BODY False names rules after their head only", () -> {
            eq(List.of("S", "S2", "Item", "ITEM2"), render.apply(clash, "##ID-SEPARATOR '_'\n##ID-USE-RULE-BODY False\n##RULES\n%ID%\n##END-RULES\n").lines().toList());
            eq(List.of("S", "S2", "Item_a", "ITEM_b"), render.apply(clash, "##ID-SEPARATOR '_'\n##ID-USE-RULE-BODY True\n##RULES\n%ID%\n##END-RULES\n").lines().toList());
            eq(List.of("S", "S2", "Item_a", "ITEM_b"), render.apply(clash, "##ID-SEPARATOR '_'\n##ID-USE-RULE-BODY anything-but-false\n##RULES\n%ID%\n##END-RULES\n").lines().toList());
        });
        test("rule names use content terminals only", () -> {
            String rules = render.apply(calc, "##ID-SEPARATOR '_'\n##RULES\n%ID%\n##END-RULES\n");
            check(rules.lines().anyMatch(l -> l.equals("E_Plus")), rules);          // <E> ::= <E> '+' <T>: the nonterminals are left out
            check(rules.lines().anyMatch(l -> l.equals("F_LParen_RParen")), rules);
        });
        test("Group, Type and the legacy Kind of a symbol; UNSET-VALUE", () -> {
            List<String> lines = render.apply(withGroups, "##UNSET-VALUE '-'\n##SYMBOLS\n%Name%|%Kind%|%Type%|%Group%\n##END-SYMBOLS\n").lines().toList();
            check(lines.contains("Id|1|1|-"), lines.toString());
            check(lines.contains("Comment Line|6|4|1"), "the start of a Comment Line group has Kind 6: " + lines);
            check(lines.contains("Comment Start|4|4|0") && lines.contains("Comment End|5|5|0"), lines.toString());
            check(render.apply(calc, "##SYMBOLS\n[%Group%]\n##END-SYMBOLS\n").lines().allMatch(l -> l.equals("[]")), "unset defaults to empty");
        });

        System.out.println("PGT template syntax (from ReadTemplateItem)");
        test("only a ## in the first column starts a tag", () -> {
            eq("  ##SYMBOLS\n", render.apply(calc, "  ##SYMBOLS\n"));
            eq("x ##SYMBOLS\n", render.apply(calc, "x ##SYMBOLS\n"));
            eq("\t##NOPE\n", render.apply(calc, "\t##NOPE\n"));
        });
        test("values are trimmed, quotes dropped and trimmed again", () -> {
            List<String> lines = render.apply(calc, "##DELIMITER ' , '\n##SYMBOLS\n%Name%%Delimiter%|\n##END-SYMBOLS\n").lines().toList();
            eq("EOF,|", lines.get(0));
            eq("Error,|", lines.get(1));
            check(render.apply(calc, "##ID-SEPARATOR   _  \n##SYMBOL-TABLE\n##END-SYMBOL-TABLE\nok\n").endsWith("ok\n"), "unquoted value");
            // there is no escape for a quote: three quotes are one quote character
            check(render.apply(calc, "##DELIMITER '''\n##SYMBOLS\n%Delimiter%\n##END-SYMBOLS\n").startsWith("'\n"), "quote value");
        });
        for (String[] bad : new String[][] {
                {"##SYMBOLS extra\n##END-SYMBOLS\n", "line 1", "takes no value"},
                {"##DELIMITER\n", "line 1", "needs a value"},
                {"##ID-CASE\n", "line 1", "needs a value"},
                {"##PARAMETERS\n##DELIMITER ','\n##END-PARAMETERS\n", "line 2", "not allowed inside ##PARAMETERS"},
                {"##SYMBOLS\n##LANGUAGE Java\n##END-SYMBOLS\n", "line 2", "only allowed at the top level"},
                {"##CHAR-SETS\n##END-CHAR-SETS\n", "line 1", "not allowed at the top level"},
                {"##DFA-STATES\n##END-DFA-STATES\n", "line 1", "not allowed at the top level"},
                {"##LALR-STATES\n##END-LALR-STATES\n", "line 1", "not allowed at the top level"},
                {"ok\n## nope\n", "line 2", "Malformed tag line"},
                {"##\n", "line 1", "Malformed tag line"},
                {"##ID-USE-RULE-BODY\n", "line 1", "needs a value"}}) {
            test("PGT syntax error: " + bad[2] + " (" + bad[0].strip().replace("\n", " / ") + ")", () -> {
                try {
                    render.apply(calc, bad[0]);
                    throw new AssertionError("expected TemplateException");
                } catch (TemplateException e) {
                    check(e.getMessage().contains(bad[1]) && e.getMessage().contains(bad[2]), e.getMessage());
                }
            });
        }
        test("NOTES may be a single line; tables nest their loops", () -> {
            eq("body\n", render.apply(calc, "##NOTES a single line of notes\nbody\n"));
            eq("body\n", render.apply(calc, "##NOTES\nfree ## text\nmore\n##END-NOTES\nbody\n"));
            check(render.apply(calc, "##CHAR-SET-TABLE\n##CHAR-SETS\n##CHARS\n##END-CHARS\n##END-CHAR-SETS\n##END-CHAR-SET-TABLE\n").isEmpty(), "char sets");
            check(render.apply(calc, "##DFA-TABLE\n##DFA-STATES\n##DFA-EDGES\n##END-DFA-EDGES\n##END-DFA-STATES\n##END-DFA-TABLE\n").isEmpty(), "dfa");
        });

        System.out.println("Pebble: identifier model and the Capitalized filter");
        test("Capitalized keeps the first letter upper and lowers the rest, without splitting words", () -> {
            eq("Addexp", CaseConversions.capitalized("AddExp"));
            eq("Snake_case", CaseConversions.capitalized("snake_case"));
            eq(null, CaseConversions.capitalized(null));
            eq("", CaseConversions.capitalized(""));
            eq("AddExp-Plus|Plus", pebble.apply("t.peb", "{{ rules[0].idParts | join(\"-\") | replace({\"-Number\": \"\"}) }}|{{ \"pLUS\" | Capitalized }}"));
            eq("Addexp_Plus_Number", pebble.apply("t.peb", "{{ rules[0].idParts | Capitalized | join(\"_\") }}"));
        });
        test("model: identifier text, ordinals, groups and legacy kind", () -> {
            Path dir = Files.createTempDirectory("peb");
            Path t = dir.resolve("t.peb");
            Files.writeString(t, "{% for s in symbols %}{{ s.identifier }}:{{ s.idOrdinal }}:{{ s.legacyKind }}:{{ s.group | default(\"-\") }}\n\n{% endfor %}"
                    + "{% for r in rules %}{{ r.idHead }}/{{ r.idParts | join(\"_\") }}/{{ r.idOrdinal }}/{{ r.idHeadOrdinal }}\n\n{% endfor %}");
            String clashOut = pebbleEngine.generate(t, GenerationRequest.forFile(clash, dir.resolve("o.txt")).withClock(fixed)).content();
            check(clashOut.contains("ITEM:2:") && clashOut.contains("Item:1:"), clashOut);
            check(clashOut.contains("S/S/1/1") && clashOut.contains("S/S/2/2") && clashOut.contains("Item/Item_a/1/1"), clashOut);
            String groupOut = pebbleEngine.generate(t, GenerationRequest.forFile(withGroups, dir.resolve("o.txt")).withClock(fixed)).content();
            check(groupOut.contains("CommentLine:1:6:1") && groupOut.contains("Id:1:1:-"), groupOut);
        });

        System.out.println("PGT and Pebble agree on every ID setting");
        test("converted templates name symbols and rules exactly like the PGT engine", () -> {
            CompiledGrammar simple = GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                    .build().compile(new MetaLanguageParser().parse(Path.of("samples/Simple.grm")));
            String body = "##SYMBOLS\n%ID%|%Kind%|%Group%\n##END-SYMBOLS\n##RULES\n%ID%\n##END-RULES\n";
            List<String> headers = List.of("",
                    "##ID-CASE PROPERCASE\n##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'Sym'\n##ID-RULE-PREFIX 'Rule'\n",
                    "##ID-CASE UPPERCASE\n##ID-SEPARATOR '_'\n##ID-SYMBOL-PREFIX 'SYMBOL'\n##ID-RULE-PREFIX 'RULE'\n##ID-USE-RULE-BODY False\n",
                    "##ID-CASE LOWERCASE\n##ID-USE-RULE-BODY FALSE\n##ID-RULE-PREFIX 'r x'\n",
                    "##ID-CASE CamelCase\n##ID-SEPARATOR '__'\n##UNSET-VALUE 'none'\n",
                    "##ID-CASE None\n##ID-SEPARATOR '.'\n##ID-SYMBOL-PREFIX 'a-b'\n");
            int compared = 0;
            for (String header : headers) {
                String template = header + body;
                String converted = converter.convert(template, "t.pgt").template();
                for (CompiledGrammar g : List.of(calc, punct, clash, withGroups, simple)) {
                    Path dir = Files.createTempDirectory("ids");
                    Path peb = dir.resolve("t.txt.peb");
                    Files.writeString(peb, converted);
                    GenerationRequest req = GenerationRequest.forFile(g, dir.resolve("o.txt")).withClock(fixed);
                    eq(render.apply(g, template), pebbleEngine.generate(peb, req).content());
                    compared++;
                }
            }
            eq(30, compared);
        });

        System.out.println("GOLD Builder fidelity: padding, percent signs, columns, settings, variables");
        CompiledGrammar nestedGroups = compile("\"Start Symbol\" = <S>\nId = {Letter}+\nComment Start = '(*'\nComment End = '*)'\n"
                + "Comment Block @= { Nesting = All }\nComment Line = '//'\n<S> ::= Id\n");
        CompiledGrammar tinySymbols = compile("\"Start Symbol\" = <S>\n<S> ::= a b\n");
        java.util.function.Function<List<Integer>, String> commas = list ->
                list.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        test("Value.Padded is padded on the left, ID.Padded on the right, each to the widest", () -> {
            List<String> symbols = render.apply(calc, "##SYMBOLS\n[%Value.Padded%][%ID.Padded%]\n##END-SYMBOLS\n").lines().toList();
            eq(13, symbols.size());                                   // indexes 0..12: two digits wide
            eq("[ 0][EOF       ]", symbols.get(0));                   // "Whitespace" is the longest id (10)
            eq("[12][F         ]", symbols.get(12));
            check(symbols.stream().map(String::length).distinct().count() == 1, "aligned: " + symbols);
            // rules are padded to the width of the largest SYMBOL index, as GOLD does
            List<String> rules = render.apply(calc, "##RULES\n[%Value.Padded%][%ID.Padded%]\n##END-RULES\n").lines().toList();
            eq(9, rules.size());
            check(rules.get(0).startsWith("[ 0][EPlus") && rules.get(8).startsWith("[ 8][FNumber"), rules.toString());
            check(rules.stream().map(String::length).distinct().count() == 1, "aligned: " + rules);
            check(render.apply(tinySymbols, "##SYMBOLS\n[%Value.Padded%]\n##END-SYMBOLS\n").lines().allMatch(l -> l.length() == 3), "six symbols: one digit");
        });
        test("Group.Padded, and padded variables that GOLD does not define are empty", () -> {
            String pad = " ".repeat(String.valueOf(withGroups.symbols().size() - 1).length() - 1);
            List<String> lines = render.apply(withGroups, "##UNSET-VALUE '-'\n##SYMBOLS\n[%Group%][%Group.Padded%]\n##END-SYMBOLS\n").lines().toList();
            check(lines.contains("[-][-]") && lines.contains("[0][" + pad + "0]") && lines.contains("[1][" + pad + "1]"), lines.toString());
            eq("[]\n", render.apply(calc, "##PARAMETERS\n[%Name.Padded%]\n##END-PARAMETERS\n"));
            check(render.apply(calc, "##SYMBOLS\n[%Index.Padded%]\n##END-SYMBOLS\n").lines().allMatch(l -> l.equals("[]")), "Index has no Padded variant");
        });
        test("%% is a percent sign; a name that is not a variable writes nothing", () -> {
            eq("100% sure\n", render.apply(calc, "100%% sure\n"));
            eq("a % b\n", render.apply(calc, "a % % b\n"));                         // '% %' is a blank name too
            eq("[]\n", render.apply(calc, "[%Nope%]\n"));
            eq("[]\n", render.apply(calc, "[% Name %]\n"));                         // names are not trimmed
            eq("[Calc]\n", render.apply(named, "##PARAMETERS\n[%name%]\n##END-PARAMETERS\n"));
            eq("[Calc]\n", render.apply(named, "##PARAMETERS\n[%NAME%]\n##END-PARAMETERS\n"));
        });
        test("a percent sign with no partner swallows the rest of the line, line break included", () -> {
            eq("a next\n", render.apply(calc, "a %Nope b\nnext\n"));
            eq("100%x\n", render.apply(calc, "100%\nx\n"));                          // the lone % takes the line break and becomes a %
            // the real C template line from the Kessels sample: GOLD loses the rest of the line and its break
            eq("fprintf(stdout, \"if (x) {\n", render.apply(calc, "fprintf(stdout, \"%s.\\n\", Message);\nif (x) {\n"));
        });
        test("%Col:n% pads to column n, never backwards", () -> {
            eq("ab    c\n", render.apply(calc, "ab%Col:6%c\n"));
            eq("abcdefx\n", render.apply(calc, "abcdef%Col:3%x\n"));
            eq("abc|\n", render.apply(calc, "abc%Col:3%|\n"));
            eq("Calc    |\n", render.apply(named, "##PARAMETERS\n%Name%%COL:8%|\n##END-PARAMETERS\n"));  // counts what a variable wrote
            eq("a   |\n", render.apply(calc, "a%col: 4%|\n"));
            eq("a   |\n", render.apply(calc, "a%Col:4abc%|\n"));                     // the number is read like Visual Basic's Val
            eq("a   |\n", render.apply(calc, "a%Col:4.5%|\n"));                      // rounded to even
            eq("a     |\n", render.apply(calc, "a%Col:5.5%|\n"));
            eq("a|\n", render.apply(calc, "a%Col:%|\n"));
        });
        test("settings are global: a directive stays in effect after its block, and applies to a loop from its first line", () -> {
            List<String> rules = render.apply(calc, "##SYMBOL-TABLE\n##DELIMITER ';'\n##END-SYMBOL-TABLE\n##RULES\n%Index%%Delimiter%\n##END-RULES\n").lines().toList();
            eq(List.of("0;", "1;", "2;", "3;", "4;", "5;", "6;", "7;", "8 "), rules);
            List<String> first = render.apply(calc, "##SYMBOLS\n##DELIMITER ','\n%Name%%Delimiter%|\n##END-SYMBOLS\n").lines().toList();
            eq("EOF,|", first.get(0));
            eq("Error,|", first.get(1));
            eq("F |", first.get(first.size() - 1));
        });
        test("constant names are fixed where a loop starts; a later directive changes the next loop", () -> {
            List<String> lines = render.apply(calc, "##SYMBOLS\n##ID-CASE UPPERCASE\n%ID%\n##END-SYMBOLS\n##SYMBOLS\n%ID%\n##END-SYMBOLS\n").lines().toList();
            check(lines.subList(0, 13).contains("Error") && !lines.subList(0, 13).contains("ERROR"), "first loop keeps the old case: " + lines);
            check(lines.subList(13, 26).contains("ERROR"), "second loop uses the new one: " + lines);
        });
        test("a directive in the middle of a loop body applies from there, on every pass", () -> {
            List<String> lines = render.apply(tinySymbols, "##SYMBOLS\nA%Delimiter%\n##DELIMITER '.'\nB%Delimiter%\n##END-SYMBOLS\n").lines().toList();
            eq(12, lines.size());
            eq(List.of("A", "B.", "A.", "B."), lines.subList(0, 4));               // the first pass has not seen the directive yet at "A"
            eq(List.of("A ", "B "), lines.subList(10, 12));                         // the last item shows blanks
        });
        test("##ID-CASE: a word GOLD does not know means as is", () -> {
            String plain = render.apply(punct, idTemplate);
            for (String word : List.of("Weird", "Titlecase", "snake_case", "''", "AsIs", "NONE")) {
                eq(plain, render.apply(punct, "##ID-CASE " + word + "\n" + idTemplate));
            }
            check(!plain.equals(render.apply(punct, "##ID-CASE Uppercase\n" + idTemplate)), "but known words still work");
        });
        test("Rule: Name, Symbol-Count and Symbol-List; Symbol-Index in a rule's symbols", () -> {
            List<String> lines = render.apply(calc, "##DELIMITER ','\n##RULES\n%Name%|%Symbol-Count%|%Symbol-List%\n##END-RULES\n").lines().toList();
            eq("<E>|3|" + commas.apply(calc.production(0).body()), lines.get(0));
            check(lines.get(2).startsWith("<E>|1|"), lines.get(2));
            eq("<F>|3|" + commas.apply(calc.production(7).body()), lines.get(7));
            List<Integer> body = calc.production(0).body();
            List<String> symbols = render.apply(calc, "##DELIMITER ','\n##RULES\n##RULE-SYMBOLS\n%Symbol-Index%%Delimiter%\n##END-RULE-SYMBOLS\n##END-RULES\n").lines().toList();
            eq(List.of(body.get(0) + ",", body.get(1) + ",", body.get(2) + " "), symbols.subList(0, 3));
        });
        test("Group variables: Nesting-Count, Nesting-List, Nested-Index, Nested-Name", () -> {
            List<String> lines = render.apply(nestedGroups, "##DELIMITER ','\n##GROUP-TABLE\n##GROUPS\n%Name%|%Nesting-Count%|%Nesting-List%\n"
                    + "##NESTED-GROUPS\n  %Nested-Index%=%Nested-Name%/%Index%\n##END-NESTED-GROUPS\n##END-GROUPS\n##END-GROUP-TABLE\n").lines().toList();
            eq(List.of("Comment Block|2|0,1", "  0=Comment Block/0", "  1=Comment Line/1", "Comment Line|0|"), lines);
        });
        test("the output file variables work everywhere, not only in PARAMETERS", () -> {
            eq("out.txt|out\n", render.apply(calc, "%Output-File%|%Output-File-Base%\n"));
            eq("out.txt:EOF", render.apply(calc, "##SYMBOLS\n%Output-File%:%Name%\n##END-SYMBOLS\n").lines().findFirst().orElse(""));
            check(render.apply(calc, "##RULES\n##RULE-SYMBOLS\n%Output-File-Path%\n##END-RULE-SYMBOLS\n##END-RULES\n").lines().findFirst().orElse("").endsWith("out.txt"), "nested loop");
            check(render.apply(calc, "%OutputPath%").strip().endsWith(java.io.File.separator), "the path ends with the separator");
            check(render.apply(calc, "##PARAMETERS\n%OutputFileBase%\n##END-PARAMETERS\n").startsWith("out"), "still available in PARAMETERS");
        });
        test("character set lists join with the delimiter exactly; runs of two or more are ranges", () -> {
            CompiledGrammar pairs = compile("\"Start Symbol\" = <S>\nX = [ab] [ac] {Digit}\n<S> ::= X\n");
            String out = render.apply(pairs, "##DELIMITER ','\n##RANGE-CHARS '..'\n##CHAR-SET-TABLE\n##CHAR-SETS\n%Chars.List%|%Chars.Range-List%\n##END-CHAR-SETS\n##END-CHAR-SET-TABLE\n");
            check(out.contains("97,98|97..98"), "two consecutive characters form a range: " + out);
            check(out.contains("97,99|97,99"), "a gap does not: " + out);
            check(out.contains("48,49,50,51,52,53,54,55,56,57|48..57"), out);
            check(render.apply(pairs, "##DELIMITER ' - '\n##RANGE-CHARS '~'\n##CHAR-SET-TABLE\n##CHAR-SETS\n%Chars.Range-List%\n##END-CHAR-SETS\n##END-CHAR-SET-TABLE\n").contains("97~98"), "range chars");
        });

        System.out.println("The Pebble converter reproduces them");
        test("converted templates match the PGT engine on percent signs, columns, padding, groups and settings", () -> {
            String template = "##DELIMITER ','\n##UNSET-VALUE '-'\n"
                    + "##SYMBOLS\n%Value.Padded% %Group.Padded%|%Kind%|%Group%%Delimiter% 100%% %Nope%x%Col:34%|\n##END-SYMBOLS\n"
                    + "##RULES\n%Name%|%Value.Padded%|%Symbol-Count%|%Symbol-List%|%Description.XML%\n##END-RULES\n"
                    + "##GROUP-TABLE\n##GROUPS\n%Name%|%Nesting-Count%|%Nesting-List%\n##NESTED-GROUPS\n  %Nested-Index%=%Nested-Name%/%Index%\n##END-NESTED-GROUPS\n##END-GROUPS\n##END-GROUP-TABLE\n"
                    + "##CHAR-SET-TABLE\n##RANGE-CHARS '-'\n##CHAR-SETS\n%Chars.List%|%Chars.Range-List%\n##END-CHAR-SETS\n##END-CHAR-SET-TABLE\n"
                    + "##LALR-TABLE\n##LALR-STATES\n%Index%:%Action-Count%\n##LALR-ACTIONS\n  %Symbol-Index% %Action-Name% %Action% %Value%%Delimiter%\n##END-LALR-ACTIONS\n##END-LALR-STATES\n##END-LALR-TABLE\n"
                    + "%Output-File%|%Output-File-Base%|%Output-File-Path%|%Output-Path%\n"
                    + "100%\nlast line %Name\nend\n";
            PgtToPebbleConverter.Result converted = converter.convert(template, "t.pgt");
            for (CompiledGrammar g : List.of(calc, withGroups, nestedGroups, tinySymbols)) {
                Path dir = Files.createTempDirectory("fid");                 // one directory: the output path is part of the text
                Path pgtFile = dir.resolve("t.pgt");
                Path pebFile = dir.resolve("t.txt.peb");
                Files.writeString(pgtFile, template);
                Files.writeString(pebFile, converted.template());
                GenerationRequest req = GenerationRequest.forFile(g, dir.resolve("out.txt")).withClock(fixed);
                eq(pgt.generate(pgtFile, req).content(), pebbleEngine.generate(pebFile, req).content());
            }
            check(converted.warnings().stream().anyMatch(w -> w.contains("%Nope%")), "the unknown variable is reported: " + converted.warnings());
        });
        test("a column function and the new model fields work in hand-written Pebble templates", () -> {
            eq("ab    c", pebble.apply("t.peb", "ab{{ col(6) }}c"));
            eq("abcdefx", pebble.apply("t.peb", "abcdef{{ col(3) }}x"));
            eq("Tiny Calc   |", pebble.apply("t.peb", "{{ grammar.name }}{{ col(12) }}|"));
            eq("a   b\nc  d", pebble.apply("t.peb", "a{{ col(4) }}b\nc{{ col(3) }}d"));
            eq("<Add Exp>|2|0", pebble.apply("t.peb", "{{ rules[0].name }}|{{ rules[0].terminals | length }}|{{ rules[0].paddedIndex | trim }}"));
            try {
                pebble.apply("t.peb", "{{ col('x') }}");
                throw new AssertionError("expected TemplateException");
            } catch (TemplateException e) {
                check(e.getMessage().contains("col()"), e.getMessage());
            }
        });

        System.out.println("DFA minimization");
        java.util.function.BiFunction<List<CharSet>, List<DfaState>, DfaTables> dfa = (sets, states) -> new DfaTables(sets, states, 0);
        test("states that behave the same are merged, even when their edges are split differently", () -> {
            // 0 --c--> A, 0 --d--> B;  A: a->X, b->Y;  B: {a,b}->X;  X and Y both accept symbol 1
            DfaTables in = dfa.apply(List.of(CharSet.of("a"), CharSet.of("b"), CharSet.of("ab"), CharSet.of("c"), CharSet.of("d")), List.of(
                    DfaState.builder().edge(3, 1).edge(4, 2).build(),
                    DfaState.builder().edge(0, 3).edge(1, 4).build(),
                    DfaState.builder().edge(2, 3).build(),
                    DfaState.builder().accept(1).build(),
                    DfaState.builder().accept(1).build()));
            DfaTables out = new DfaMinimizer().minimize(in);
            eq(3, out.states().size());
            eq(1, out.states().get(0).edges().size());                       // c and d now lead to the same state
            eq(CharSet.of("cd"), out.charSets().get(out.states().get(0).edges().get(0).charSetIndex()));
            eq(CharSet.of("ab"), out.charSets().get(out.states().get(1).edges().get(0).charSetIndex()));
            eq(2, out.charSets().size());
            eq(1, out.states().get(2).acceptSymbol());
        });
        test("states accepting different symbols are never merged", () -> {
            DfaTables in = dfa.apply(List.of(CharSet.of("a"), CharSet.of("b")), List.of(
                    DfaState.builder().edge(0, 1).edge(1, 2).build(),
                    DfaState.builder().accept(5).build(),
                    DfaState.builder().accept(6).build()));
            eq(3, new DfaMinimizer().minimize(in).states().size());
        });
        test("a state with no way out is not merged with a missing transition (errors stay where they were)", () -> {
            // 0 --x--> P, 0 --y--> R;  P --a--> T;  R and T have no edges and accept nothing.
            // P must stay distinct from R: reading 'x' then 'a' gets further than reading 'y' then 'a'.
            DfaTables in = dfa.apply(List.of(CharSet.of("x"), CharSet.of("y"), CharSet.of("a")), List.of(
                    DfaState.builder().edge(0, 1).edge(1, 2).build(),
                    DfaState.builder().edge(2, 3).build(),
                    DfaState.builder().build(),
                    DfaState.builder().build()));
            DfaTables out = new DfaMinimizer().minimize(in);
            eq(3, out.states().size());                                        // R and T merged, P kept
            eq(1, out.states().get(1).edges().size());
        });
        test("unreachable states disappear and the initial state becomes 0", () -> {
            DfaTables in = new DfaTables(List.of(CharSet.of("a")), List.of(
                    DfaState.builder().accept(9).build(),                      // unreachable
                    DfaState.builder().edge(0, 2).build(),                     // the initial state
                    DfaState.builder().accept(1).build()), 1);
            DfaTables out = new DfaMinimizer().minimize(in);
            eq(2, out.states().size());
            eq(0, out.initialState());
            eq(1, out.states().get(1).acceptSymbol());
            eq(-1, out.states().get(0).acceptSymbol());
        });
        test("minimizing twice changes nothing", () -> {
            DfaTables once = new DfaMinimizer().minimize(new SubsetConstructionDfaBuilder().build(
                    List.of(new com.goldparser.generator.LexicalPattern(2, "n", RegexNode.plus(RegexNode.set(CharSet.range('0', '9')))),
                            new com.goldparser.generator.LexicalPattern(3, "w", RegexNode.plus(RegexNode.set(CharSet.of(" "))))),
                    false, GenerationListener.silent()));
            eq(once, new DfaMinimizer().minimize(once));
        });

        java.util.function.BiFunction<Path, Boolean, CompiledGrammar> compileSample = (file, minimize) ->
                GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                        .dfaBuilder(minimize ? new MinimizingDfaTableBuilder(new SubsetConstructionDfaBuilder()) : new SubsetConstructionDfaBuilder())
                        .build().compile(new MetaLanguageParser().parse(file));
        test("every sample grammar: the minimized DFA is exactly equivalent, minimal, and lexes the same", () -> {
            java.util.Random random = new java.util.Random(42);
            String alphabet = " \n\t\r(){}[]<>+-*/=;,.:'\"_#$%&|^~!?@\\0123456789abcxyzABCXYZ/*\u00e9";
            int checked = 0;
            try (Stream<Path> files = Files.list(Path.of("samples"))) {
                for (Path f : files.filter(p -> p.toString().endsWith(".grm")).sorted().toList()) {
                    CompiledGrammar full = compileSample.apply(f, false);
                    CompiledGrammar min = compileSample.apply(f, true);
                    eq(null, DfaCheck.difference(full, min));                               // same accepts, same failures
                    check(min.dfaStates().size() <= full.dfaStates().size(), f + ": not larger");
                    if (full.dfaStates().size() <= 200) {
                        eq(DfaCheck.classes(full), min.dfaStates().size());                 // as small as an independent algorithm gets
                    }
                    for (int k = 0; k < 150; k++) {
                        StringBuilder in = new StringBuilder();
                        for (int j = 1 + random.nextInt(40); j > 0; j--) {
                            in.append(alphabet.charAt(random.nextInt(alphabet.length())));
                        }
                        eq(DfaCheck.tokens(full, in.toString()), DfaCheck.tokens(min, in.toString()));
                    }
                    checked++;
                }
            }
            check(checked >= 10, "all samples were checked: " + checked);
        });
        test("the decorator reports the size before and after", () -> {
            List<String> stages = new ArrayList<>();
            GrammarCompiler.builder().conflictStrategy(new ShiftOverReduceStrategy())
                    .dfaBuilder(new MinimizingDfaTableBuilder(new SubsetConstructionDfaBuilder()))
                    .listener(new GenerationListener() {
                        @Override public void stageCompleted(String stage, String summary) { stages.add(stage + ": " + summary); }
                    }).build().compile(new MetaLanguageParser().parse(Path.of("samples/json.grm")));
            check(stages.stream().anyMatch(s -> s.startsWith("DFA minimization: 43 -> 36 states")), stages.toString());
        });

        System.out.println("compile --minimize");
        java.util.function.Function<String, Integer> dfaStates = output -> {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+) DFA states").matcher(output);
            check(m.find(), output);
            return Integer.parseInt(m.group(1));
        };
        test("--minimize shrinks the table, reports it, and is off by default", () -> {
            Path dir = Files.createTempDirectory("min");
            Cli plain = cli.apply(new String[] {"compile", "samples/json.grm", "-o", dir.resolve("plain.cgt").toString()});
            Cli minimized = cli.apply(new String[] {"compile", "samples/json.grm", "-o", dir.resolve("min.cgt").toString(), "--minimize"});
            eq(0, plain.code());
            eq(0, minimized.code());
            check(!plain.out().contains("DFA minimization"), "nothing reported without the flag: " + plain.out());
            check(minimized.out().contains("DFA minimization: 43 -> 36 states"), minimized.out());
            eq(43, dfaStates.apply(plain.out()));
            eq(36, dfaStates.apply(minimized.out().lines().filter(l -> l.startsWith("Wrote")).findFirst().orElse("")));
            check(Files.size(dir.resolve("min.cgt")) < Files.size(dir.resolve("plain.cgt")), "smaller file");
            // the same language
            CgtSerializationStrategy cgt = new CgtSerializationStrategy();
            CompiledGrammar a = cgt.fromBytes(Files.readAllBytes(dir.resolve("plain.cgt")));
            CompiledGrammar b = cgt.fromBytes(Files.readAllBytes(dir.resolve("min.cgt")));
            eq(null, DfaCheck.difference(a, b));
            String json = "{\"a\": [1, -2.5e3, true, null], \"b\": {\"c\": \"d\"}}";
            eq(new LalrParser(a).parse(json).orElseThrow().accept(new SourceTextVisitor()), new LalrParser(b).parse(json).orElseThrow().accept(new SourceTextVisitor()));
            check(!new LalrParser(b).parse("{\"a\" 1}").isAccepted(), "still rejects");
        });
        test("--minimize works with every format and together with --verbose and --conflicts", () -> {
            Path dir = Files.createTempDirectory("min");
            for (String ext : List.of("egt", "json")) {
                Cli r = cli.apply(new String[] {"compile", "samples/json.grm", "-o", dir.resolve("m." + ext).toString(), "--minimize"});
                eq(0, r.code());
            }
            eq(DfaCheck.difference(new EgtSerializationStrategy().fromBytes(Files.readAllBytes(dir.resolve("m.egt"))),
                    new JsonSerializationStrategy().fromBytes(Files.readAllBytes(dir.resolve("m.json")))), null);
            Cli verbose = cli.apply(new String[] {"compile", "samples/Simple.grm", "--conflicts", "shift", "--minimize", "-v", "-o", dir.resolve("s.cgt").toString()});
            eq(0, verbose.code());
            check(verbose.out().contains("Lexer DFA: 58 states") && verbose.out().contains("DFA minimization: 62 -> 58 states"), verbose.out());
        });
        test("compile --help describes --minimize", () -> {
            String help = cli.apply(new String[] {"compile", "--help"}).out();
            check(help.contains("--minimize") && help.contains("Merge lexer DFA states that cannot be told apart. The lexer behaves exactly")
                    && help.contains("the same (including where it reports errors) with a smaller table."), help);
        });

        System.out.println("Line comments with an explicit Whitespace terminal");
        String commentGrammar = "\"Start Symbol\" = <S>\nId = {Letter}+\nWhitespace = {Whitespace}+\nComment Start = '/*'\nComment End = '*/'\nComment Line = '//'\n<S> ::= <S> Id | Id\n";
        test("a line comment ends at the line break even when Whitespace is written to include it", () -> {
            List<String> warnings = new ArrayList<>();
            CompiledGrammar g = GrammarCompiler.builder().listener(new GenerationListener() {
                @Override public void warning(String m) { warnings.add(m); }
            }).build().compile(new MetaLanguageParser().parse(commentGrammar));
            eq(List.of(), warnings);                                              // no NewLine/Whitespace ambiguity
            LalrParser p = new LalrParser(g);
            for (String input : List.of("x // c\ny", "x // c\n   y", "x // c\r\ny", "x // c\r\n\t y", "x /* b */ // c\n y")) {
                eq("x y", p.parse(input).orElseThrow().accept(new SourceTextVisitor()));
            }
            eq("x y z", p.parse("x // one\n  y // two\n\n z // end").orElseThrow().accept(new SourceTextVisitor()));
            eq("x", p.parse("x // only a comment").orElseThrow().accept(new SourceTextVisitor()));
        });
        test("without a line group, Whitespace is left as written; the fix also holds when minimized", () -> {
            CompiledGrammar plainWs = compile("Id = {Letter}+\nWhitespace = {Whitespace}+\n<S> ::= <S> Id | Id\n");
            eq("a b", new LalrParser(plainWs).parse("a\n\n  b").orElseThrow().accept(new SourceTextVisitor()));
            CompiledGrammar g = GrammarCompiler.builder().dfaBuilder(new MinimizingDfaTableBuilder(new SubsetConstructionDfaBuilder()))
                    .build().compile(new MetaLanguageParser().parse(commentGrammar));
            eq("x y", new LalrParser(g).parse("x // c\n   y").orElseThrow().accept(new SourceTextVisitor()));
        });
        test("the dlex sample lexes comments correctly", () -> {
            CompiledGrammar g = compileSample.apply(Path.of("samples/dlex.grm"), true);
            eq(List.of("Identifier", "Identifier"), DfaCheck.names(g, "x // c\n   y"));
            eq(List.of("Identifier", "Identifier", "Identifier"), DfaCheck.names(g, "x /* c */ y // end\r\n z"));
        });
        test("RegexNode: alphabet and without", () -> {
            RegexNode digitsAndSpace = RegexNode.alt(RegexNode.plus(RegexNode.set(CharSet.range('0', '9'))), RegexNode.literal(" \n"));
            eq(CharSet.range('0', '9').union(CharSet.of(" \n")), digitsAndSpace.alphabet());
            RegexNode cleaned = digitsAndSpace.without(CharSet.of("\n5"));
            eq(CharSet.range('0', '9').minus(CharSet.of("5")).union(CharSet.of(" ")), cleaned.alphabet());
            check(!cleaned.alphabet().contains('\n'), "the literal lost its newline");
            eq(RegexNode.literal("ab"), RegexNode.literal("ab").without(CharSet.of("z")));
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

    /** Independent checks of lexer DFAs: exact equivalence, a pairwise minimality oracle, and tokenization. */
    private static final class DfaCheck {
        private DfaCheck() { }

        static Integer next(CompiledGrammar g, int state, int ch) {
            for (com.goldparser.model.DfaEdge e : g.dfaState(state).edges()) {
                if (g.charSet(e.charSetIndex()).contains(ch)) {
                    return e.target();
                }
            }
            return null;
        }

        static java.util.TreeSet<Integer> points(CompiledGrammar g, int state) {
            java.util.TreeSet<Integer> p = new java.util.TreeSet<>();
            p.add(0);
            for (com.goldparser.model.DfaEdge e : g.dfaState(state).edges()) {
                for (CharSet.Range r : g.charSet(e.charSetIndex()).ranges()) {
                    p.add(r.lo());
                    if (r.hi() < CharSet.MAX_CHAR) {
                        p.add(r.hi() + 1);
                    }
                }
            }
            return p;
        }

        /** @return {@code null} if both DFAs accept the same symbol everywhere and have a transition exactly where the other has */
        static String difference(CompiledGrammar a, CompiledGrammar b) {
            java.util.Deque<int[]> queue = new java.util.ArrayDeque<>();
            java.util.Set<Long> seen = new java.util.HashSet<>();
            queue.add(new int[] {a.initialDfaState(), b.initialDfaState()});
            seen.add(((long) a.initialDfaState() << 32) | b.initialDfaState());
            while (!queue.isEmpty()) {
                int[] pair = queue.poll();
                if (a.dfaState(pair[0]).acceptSymbol() != b.dfaState(pair[1]).acceptSymbol()) {
                    return "accepted symbols differ at " + java.util.Arrays.toString(pair);
                }
                java.util.TreeSet<Integer> chars = points(a, pair[0]);
                chars.addAll(points(b, pair[1]));
                for (int ch : chars) {
                    Integer x = next(a, pair[0], ch);
                    Integer y = next(b, pair[1], ch);
                    if ((x == null) != (y == null)) {
                        return "a transition exists on only one side for character " + ch + " at " + java.util.Arrays.toString(pair);
                    }
                    if (x != null && seen.add(((long) x << 32) | y)) {
                        queue.add(new int[] {x, y});
                    }
                }
            }
            return null;
        }

        /** Number of classes of indistinguishable states, by the table-filling algorithm (a different method than the minimizer's). */
        static int classes(CompiledGrammar g) {
            int n = g.dfaStates().size();
            java.util.TreeSet<Integer> all = new java.util.TreeSet<>();
            all.add(0);
            for (int s = 0; s < n; s++) {
                all.addAll(points(g, s));
            }
            int[] chars = all.stream().mapToInt(Integer::intValue).toArray();
            int[][] delta = new int[n][chars.length];
            for (int s = 0; s < n; s++) {
                for (int c = 0; c < chars.length; c++) {
                    Integer t = next(g, s, chars[c]);
                    delta[s][c] = t == null ? -1 : t;
                }
            }
            boolean[][] distinct = new boolean[n][n];
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < i; j++) {
                    distinct[i][j] = g.dfaState(i).acceptSymbol() != g.dfaState(j).acceptSymbol();
                }
            }
            boolean changed = true;
            while (changed) {
                changed = false;
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < i; j++) {
                        if (distinct[i][j]) {
                            continue;
                        }
                        for (int c = 0; c < chars.length; c++) {
                            int x = delta[i][c];
                            int y = delta[j][c];
                            if ((x < 0) != (y < 0) || (x >= 0 && x != y && distinct[Math.max(x, y)][Math.min(x, y)])) {
                                distinct[i][j] = true;
                                changed = true;
                                break;
                            }
                        }
                    }
                }
            }
            int classes = 0;
            for (int i = 0; i < n; i++) {
                boolean first = true;
                for (int j = 0; j < i && first; j++) {
                    first = distinct[i][j];
                }
                classes += first ? 1 : 0;
            }
            return classes;
        }

        static String tokens(CompiledGrammar g, String input) {
            com.goldparser.engine.DfaLexer lexer = new com.goldparser.engine.DfaLexer(g, input, new com.goldparser.engine.DefaultTokenFactory());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5000; i++) {
                com.goldparser.engine.Token t = lexer.nextToken();
                sb.append(t.symbol().index()).append(':').append(t.text()).append('@').append(t.position()).append(' ');
                if (t.symbol().kind() == com.goldparser.model.SymbolKind.END_OF_FILE) {
                    break;
                }
            }
            return sb.toString();
        }

        static List<String> names(CompiledGrammar g, String input) {
            com.goldparser.engine.DfaLexer lexer = new com.goldparser.engine.DfaLexer(g, input, new com.goldparser.engine.DefaultTokenFactory());
            List<String> names = new ArrayList<>();
            for (com.goldparser.engine.Token t = lexer.nextToken(); t.symbol().kind() != com.goldparser.model.SymbolKind.END_OF_FILE; t = lexer.nextToken()) {
                names.add(t.symbol().name());
            }
            return names;
        }
    }
}
