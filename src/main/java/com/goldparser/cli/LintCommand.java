package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.JsonDiagnosticRenderer;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.diagnostic.TextDiagnosticRenderer;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.io.SerializationStrategy;
import com.goldparser.lint.GrammarLinter;
import com.goldparser.lint.LintCheck;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code lint}: warns about likely mistakes in a grammar ({@code .grm}) or a compiled grammar table. */
public final class LintCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("--skip");
    private static final Set<String> FLAGS = Set.of("--json-diagnostics");
    /** Exit code for a file that cannot be read or a grammar that does not compile (same number as usage errors). */
    private static final int ERROR = ExitCodes.USAGE;
    /** Exit code when something was found. */
    private static final int FINDINGS = ExitCodes.FAILURE;

    private final SerializationRegistry formats;

    /** Creates the command with the built-in table formats. */
    public LintCommand() {
        this(SerializationRegistry.withDefaults());
    }

    /** @param formats the compiled-table formats this command can read */
    public LintCommand(SerializationRegistry formats) {
        this.formats = formats;
    }

    @Override
    public String name() {
        return "lint";
    }

    @Override
    public String description() {
        return "Look for likely mistakes in a .grm or .cgt grammar";
    }

    @Override
    public String help() {
        StringBuilder checks = new StringBuilder();
        for (LintCheck c : LintCheck.values()) {
            checks.append(String.format("  %-17s %s%n", c.id(), c.description()));
        }
        return """
                Look for likely mistakes in a grammar (a .grm file, or a compiled .cgt file).

                Usage: %s lint [options] <grammar.grm | language.cgt>

                Checks:
                %s

                Options:
                  --skip <checks>       Do not run these checks (comma separated, for example left-recursion)
                  --json-diagnostics    All findings as one JSON document on stdout
                  -h, --help, /?        Displays this help screen

                Findings are shown like compiler messages, with the line of the grammar, when the input is a .grm
                file; for a .cgt (which has no source text) they are plain lines.

                Exit code: 0 = nothing found, 1 = findings, 2 = usage error, unreadable file or a grammar that does
                not compile.
                """.formatted(CommandLineRunner.PROGRAM, checks.toString().stripTrailing());
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        Path input = Path.of(parsed.singlePositional("grammar file"));
        Set<LintCheck> skipped = skipped(parsed.value("--skip").orElse(""));
        boolean json = parsed.flag("--json-diagnostics");
        String extension = extension(input);
        boolean isSource = extension.equals("grm");
        SerializationStrategy format = isSource ? null : formats.forExtension(extension).orElseThrow(
                () -> new UsageException("Cannot tell the kind of '" + input.getFileName()
                        + "': name it .grm, .cgt or .egt"));
        if (!Files.isRegularFile(input)) {
            err.println("error: cannot read " + input);
            return ERROR;
        }

        List<Diagnostic> findings;
        String source = "";
        if (isSource) {
            source = Files.readString(input, StandardCharsets.UTF_8);
            try {
                findings = lintSource(source, skipped);
            } catch (GrammarSyntaxException e) {
                return fail(ParseDiagnostics.of(e), input, source, json, err);
            } catch (GrammarCompilationException e) {
                return fail(ParseDiagnostics.of(e), input, source, json, err);
            }
        } else {
            CompiledGrammar grammar;
            try {
                grammar = format.fromBytes(Files.readAllBytes(input));
            } catch (UncheckedIOException | IllegalArgumentException | IllegalStateException e) {
                err.println("error: " + input + ": " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()));
                return ERROR;
            }
            findings = new GrammarLinter(grammar, null, List.of(), skipped).run();
        }

        if (json) {
            out.println(new JsonDiagnosticRenderer(input.toString()).render(findings));
        } else {
            out.print(new TextDiagnosticRenderer(input.toString(), source).render(findings));
        }
        return findings.isEmpty() ? ExitCodes.OK : FINDINGS;
    }

    /** Compiles the grammar (settling conflicts in favour of shift, to get a table) and lints it. */
    private static List<Diagnostic> lintSource(String source, Set<LintCheck> skipped) {
        GrammarDefinition definition = new MetaLanguageParser().parse(source);
        List<GrammarCompilationException.Problem> conflicts = List.of();
        CompiledGrammar grammar;
        try {
            grammar = compiler(false).compile(definition);
        } catch (GrammarCompilationException e) {
            if (e.details().isEmpty() || e.details().stream().anyMatch(p -> p.conflict() == null)) {
                throw e;
            }
            conflicts = e.details();
            grammar = compiler(true).compile(definition);
        }
        return new GrammarLinter(grammar, definition, conflicts, skipped).run();
    }

    private static GrammarCompiler compiler(boolean lenient) {
        return GrammarCompiler.builder().requireStartSymbol(true)
                .conflictStrategy(lenient ? new ShiftOverReduceStrategy() : new StrictConflictStrategy())
                .build();
    }

    private static int fail(List<Diagnostic> diagnostics, Path input, String source, boolean json, PrintStream err) {
        if (json) {
            err.println(new JsonDiagnosticRenderer(input.toString()).render(diagnostics));
        } else {
            err.print(new TextDiagnosticRenderer(input.toString(), source).render(diagnostics));
        }
        return ERROR;
    }

    private static Set<LintCheck> skipped(String list) {
        Set<LintCheck> out = EnumSet.noneOf(LintCheck.class);
        for (String id : list.split(",")) {
            String name = id.strip().toLowerCase(Locale.ROOT);
            if (!name.isEmpty()) {
                out.add(LintCheck.byId(name).orElseThrow(() -> new UsageException("Unknown check '" + name + "' (use "
                        + String.join(", ", java.util.Arrays.stream(LintCheck.values()).map(LintCheck::id).toList())
                        + ")")));
            }
        }
        return out;
    }

    private static String extension(Path file) {
        String n = file.getFileName().toString();
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
