package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.diagnostic.TextDiagnosticRenderer;
import com.goldparser.format.TextFile;
import com.goldparser.generator.ConflictResolutionStrategy;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.ShiftOverReduceStrategy;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.template.GeneratedFile;
import com.goldparser.template.GenerationRequest;
import com.goldparser.template.TemplateEngine;
import com.goldparser.template.TemplateEngineRegistry;
import com.goldparser.template.pgt.PgtTemplateInfo;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code skeleton}: generates source code from a compiled grammar and a program template. */
public final class SkeletonCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--output", "--eol", "--charset", "--conflicts");
    private static final Set<String> FLAGS = Set.of("--info");

    private final TemplateEngineRegistry engines;
    private final SerializationRegistry formats;

    /** Creates the command with the built-in template engines and grammar formats. */
    public SkeletonCommand() {
        this(TemplateEngineRegistry.withDefaults(), SerializationRegistry.withDefaults());
    }

    /**
     * @param engines the template engines available to this command
     * @param formats the grammar formats this command can read
     */
    public SkeletonCommand(TemplateEngineRegistry engines, SerializationRegistry formats) {
        this.engines = engines;
        this.formats = formats;
    }

    @Override
    public String name() {
        return "skeleton";
    }

    @Override
    public String description() {
        return "Generate code from a GOLD program template (.pgt)";
    }

    @Override
    public String help() {
        return """
                Usage: %s skeleton <grammar> <template> [options]
                       %s skeleton --info <template.pgt>

                Generates source code (constants, case statements, table dumps, a starter program, ...)
                by applying a template to a compiled grammar: a GOLD program template (.pgt) or a Pebble
                template (.peb, e.g. Constants.java.peb; see '%s pgt2pebble').

                Arguments:
                  <grammar>              A .grm source (compiled in memory, as '%s compile' would), or a
                                         compiled grammar table: a .cgt, .egt or .json file
                  <template>             Template file (supported: %s)

                Options:
                  -o, --output <file>    Output file (default: next to the grammar, named after it, with the
                                         extension the template asks for)
                  --eol <lf|crlf|platform>
                                         Line endings of the generated file (default: platform)
                  --charset <name>       Encoding of the generated file (default: UTF-8)
                  --conflicts <policy>   For a .grm grammar: strict (default) or shift, as in 'compile'
                  --info                 Show the template's description (name, language, engine, author, file
                                         extension, identifier settings and notes) instead of generating
                                         anything. Takes only the template, which must be a .pgt file.
                  -h, --help             Show this help

                Exit codes: 0 success, 1 generation failed, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM, CommandLineRunner.PROGRAM, CommandLineRunner.PROGRAM,
                CommandLineRunner.PROGRAM,
                String.join(", ", engines.supportedExtensions().stream().map(e -> "." + e).toList()));
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        if (parsed.flag("--info")) {
            return info(parsed, out);
        }
        String lineBreak = lineBreak(parsed.value("--eol").orElse("platform"));
        Charset charset = charset(parsed.value("--charset").orElse("UTF-8"));
        List<String> files = parsed.requirePositionals("grammar file", "template file");
        Path grammarFile = Path.of(files.get(0));
        Path templateFile = Path.of(files.get(1));

        TemplateEngine engine = engines.forTemplate(templateFile).orElseThrow(() -> new UsageException(
                "No template engine handles '" + templateFile + "' (supported extensions: "
                        + String.join(", ", engines.supportedExtensions()) + ")"));
        String conflicts = parsed.value("--conflicts").orElse("strict");
        CompiledGrammar grammar;
        try {
            grammar = loadGrammar(grammarFile, conflicts);
        } catch (CompileFailure e) {
            err.print(e.report);
            return ExitCodes.FAILURE;
        }

        GenerationRequest request = parsed.value("-o", "--output")
                .map(o -> GenerationRequest.forFile(grammar, Path.of(o)))
                .orElseGet(() -> GenerationRequest.forDirectory(grammar, directoryOf(grammarFile), baseNameOf(grammarFile)));

        GeneratedFile generated = engine.generate(templateFile, request);
        String content = generated.content().replace("\r\n", "\n").replace("\n", lineBreak);
        Files.writeString(generated.path(), content, charset);
        out.println("Wrote " + generated.path());
        return ExitCodes.OK;
    }

    /** {@code --info}: prints the description of a .pgt template. */
    private static int info(Arguments parsed, PrintStream out) throws IOException {
        Path template = Path.of(parsed.requirePositionals("template file").get(0));
        if (!template.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pgt")) {
            throw new UsageException("--info only works with .pgt files, not '" + template + "'");
        }
        if (!Files.isRegularFile(template)) {
            throw new IOException("Template file not found: " + template);
        }
        out.print(PgtTemplateInfo.describe(template).replace("\n", System.lineSeparator()));
        return ExitCodes.OK;
    }

    private static String lineBreak(String name) {
        switch (name.toLowerCase(Locale.ROOT)) {
            case "lf": return "\n";
            case "crlf": return "\r\n";
            case "platform": return System.lineSeparator();
            default: throw new UsageException("Unknown --eol '" + name + "' (use lf, crlf or platform)");
        }
    }

    private static Charset charset(String name) {
        try {
            return Charset.forName(name);
        } catch (IllegalArgumentException e) {   // unsupported or illegal name
            throw new UsageException("Unknown --charset '" + name + "'");
        }
    }

    /** A grammar source that did not compile; carries the rendered diagnostics. */
    private static final class CompileFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final transient String report;

        CompileFailure(String report) {
            super(null, null, false, false);
            this.report = report;
        }
    }

    private CompiledGrammar loadGrammar(Path file, String conflicts) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("Grammar file not found: " + file);
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".grm")) {
            return compileSource(file, conflicts);
        }
        try {
            return formats.load(file);
        } catch (IllegalArgumentException e) {
            throw new UsageException("'" + file + "' is neither a .grm source nor a compiled grammar ("
                    + String.join(", ", formats.supportedExtensions().stream().map(ext -> "." + ext).toList()) + ")");
        }
    }

    /** Compiles a .grm file in memory with the defaults of {@code compile}. */
    private static CompiledGrammar compileSource(Path file, String conflicts) throws IOException {
        ConflictResolutionStrategy strategy;
        switch (conflicts) {
            case "strict": strategy = new StrictConflictStrategy(); break;
            case "shift": strategy = new ShiftOverReduceStrategy(); break;
            default: throw new UsageException("Unknown conflict policy '" + conflicts + "' (use strict or shift)");
        }
        String source = TextFile.readSource(file);
        List<Diagnostic> diagnostics = new ArrayList<>();
        MetaLanguageParser parser = new MetaLanguageParser();
        try {
            var definition = parser.parse(source);
            return GrammarCompiler.builder()
                    .conflictStrategy(strategy)
                    .requireStartSymbol(true)
                    .build()
                    .compile(definition);
        } catch (GrammarSyntaxException e) {
            diagnostics.addAll(ParseDiagnostics.of(e));
        } catch (GrammarCompilationException e) {
            diagnostics.addAll(ParseDiagnostics.of(e));
        }
        throw new CompileFailure(new TextDiagnosticRenderer(file.toString(), source).render(diagnostics));
    }

    private static Path directoryOf(Path file) {
        return file.toAbsolutePath().getParent();
    }

    private static String baseNameOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
