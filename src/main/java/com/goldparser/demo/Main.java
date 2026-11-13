package com.goldparser.demo;

import com.goldparser.engine.LalrParser;
import com.goldparser.engine.ParseResult;
import com.goldparser.generator.Associativity;
import com.goldparser.generator.Conflict;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.PrecedenceStrategy;
import com.goldparser.generator.Resolution;
import com.goldparser.grammar.GrammarBuilder;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.grammar.RegexNode;
import com.goldparser.io.CgtSerializationStrategy;
import com.goldparser.io.JsonSerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.visitor.TreePrinter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runnable demonstration:
 * <ol>
 *   <li>reads a GOLD grammar, compiles it to DFA + LALR(1) tables and reports progress through a listener;</li>
 *   <li>stores the tables as CGT and JSON and proves both reload to an identical grammar;</li>
 *   <li>parses expressions into Reduction trees and evaluates them with a Visitor;</li>
 *   <li>shows syntax and lexical errors;</li>
 *   <li>builds an ambiguous grammar with the fluent builder and settles its conflicts with a precedence strategy.</li>
 * </ol>
 * Optional arguments: {@code Main [expression ...]} to evaluate your own expressions.
 */
public final class Main {

    private Main() { }

    public static void main(String[] args) throws IOException {
        banner("1. Compile the grammar (GOLD meta-language -> DFA + LALR(1) tables)");
        GrammarDefinition definition = new MetaLanguageParser().parse(readResource("/grammars/arithmetic.grm"));
        GenerationListener progress = new GenerationListener() {
            @Override public void stageCompleted(String stage, String summary) {
                System.out.printf("  %-14s %s%n", stage, summary);
            }
            @Override public void warning(String message) {
                System.out.println("  warning: " + message);
            }
        };
        CompiledGrammar grammar = GrammarCompiler.builder().listener(progress).build().compile(definition);
        System.out.println("  Result: " + grammar);
        System.out.println("  Productions:");
        grammar.productions().forEach(p -> System.out.printf("    %2d  %s%n", p.index(), grammar.format(p)));

        banner("2. Serialize the compiled grammar (Strategy: CGT binary vs JSON)");
        CgtSerializationStrategy cgt = new CgtSerializationStrategy();
        JsonSerializationStrategy json = new JsonSerializationStrategy();
        Path outDir = Files.createDirectories(Path.of("out"));
        byte[] cgtBytes = cgt.toBytes(grammar);
        byte[] jsonBytes = json.toBytes(grammar);
        Files.write(outDir.resolve("arithmetic.cgt"), cgtBytes);
        Files.write(outDir.resolve("arithmetic.json"), jsonBytes);
        System.out.printf("  arithmetic.cgt  %,d bytes, reloads identical: %b%n", cgtBytes.length,
                cgt.fromBytes(cgtBytes).equals(grammar));
        System.out.printf("  arithmetic.json %,d bytes, reloads identical: %b%n", jsonBytes.length,
                json.fromBytes(jsonBytes).equals(grammar));
        System.out.println("  (written to " + outDir.toAbsolutePath() + ")");

        banner("3. Parse into a Reduction tree and evaluate with a Visitor");
        AtomicInteger reductions = new AtomicInteger();
        LalrParser parser = new LalrParser(grammar).addSemanticListener(r -> reductions.incrementAndGet());
        ExpressionEvaluator evaluator = new ExpressionEvaluator();

        String first = "1 + 2 * 3";
        ParseResult result = parser.parse(first);
        System.out.println("  Input: " + first);
        System.out.println(indent(TreePrinter.print(result.orElseThrow())));
        System.out.println("  Value: " + format(result.orElseThrow().accept(evaluator))
                + "   (" + reductions.get() + " reductions seen by the semantic listener)");
        System.out.println();

        String[] inputs = args.length > 0 ? args : new String[] {
            "(1 + 2) * 3", "10 / 4 - 1", "-(2 + 3) * 4", "2 * (3 + 4) - 5 / (1 + 1)", "1.5 * 4", "2 - -3"};
        for (String in : inputs) {
            evaluate(parser, evaluator, in);
        }

        banner("4. Errors are reported with positions and expected symbols");
        for (String bad : new String[] {"2 + * 3", "(1 + 2", "4 $ 5", "7 / (3 - 3)"}) {
            evaluate(parser, evaluator, bad);
        }

        banner("5. Builder + Strategy: an ambiguous grammar, resolved by operator precedence");
        GrammarDefinition ambiguous = GrammarBuilder.grammar("Ambiguous Expressions")
                .startSymbol("Expr")
                .terminal("Number", RegexNode.plus(RegexNode.set(PredefinedCharSets.find("Digit").orElseThrow())))
                .rule("Expr")
                    .alt("<Expr>", "'+'", "<Expr>")
                    .alt("<Expr>", "'-'", "<Expr>")
                    .alt("<Expr>", "'*'", "<Expr>")
                    .alt("<Expr>", "'/'", "<Expr>")
                    .alt("'('", "<Expr>", "')'")
                    .alt("Number")
                    .done()
                .build();
        try {
            GrammarCompiler.withDefaults().compile(ambiguous);
        } catch (GrammarCompilationException e) {
            System.out.println("  Strict strategy rejects it, as GOLD would (" + e.problems().size()
                    + " conflicts). First one:");
            System.out.println(indent(e.problems().get(0)));
        }
        AtomicInteger resolved = new AtomicInteger();
        CompiledGrammar withPrecedence = GrammarCompiler.builder()
                .conflictStrategy(new PrecedenceStrategy()
                        .level(1, Associativity.LEFT, "+", "-")
                        .level(2, Associativity.LEFT, "*", "/"))
                .listener(new GenerationListener() {
                    @Override public void conflictResolved(Conflict c, Resolution.Choose choice) {
                        resolved.incrementAndGet();
                    }
                })
                .build().compile(ambiguous);
        System.out.println("  Precedence strategy resolved " + resolved.get() + " conflicts -> " + withPrecedence);
        LalrParser ambiguousParser = new LalrParser(withPrecedence);
        for (String in : new String[] {"1 + 2 * 3", "8 - 3 - 2", "2 * 3 + 4 * 5", "(1 + 2) * 3"}) {
            evaluate(ambiguousParser, evaluator, in);
        }
    }

    private static void evaluate(LalrParser parser, ExpressionEvaluator evaluator, String input) {
        ParseResult result = parser.parse(input);
        switch (result) {
            case ParseResult.Accepted a -> {
                try {
                    System.out.printf("  %-28s = %s%n", input, format(a.root().accept(evaluator)));
                } catch (ArithmeticException e) {
                    System.out.printf("  %-28s evaluation error: %s%n", input, e.getMessage());
                }
            }
            case ParseResult.Rejected r -> System.out.printf("  %-28s %s%n", input, r.error().message());
        }
    }

    private static String format(double v) {
        return v == Math.rint(v) && !Double.isInfinite(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static String indent(String text) {
        return text.lines().map(l -> "    " + l).reduce((a, b) -> a + "\n" + b).orElse("");
    }

    private static void banner(String title) {
        System.out.println();
        System.out.println("== " + title);
    }

    private static String readResource(String path) throws IOException {
        try (InputStream in = Main.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Missing resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
