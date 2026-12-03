package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.diagnostic.TextDiagnosticRenderer;
import com.goldparser.format.TextFile;
import com.goldparser.generator.ConflictResolutionStrategy;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GenerationListener;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.io.SerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.template.GeneratedFile;
import com.goldparser.template.GenerationRequest;
import com.goldparser.template.TemplateEngine;
import com.goldparser.template.TemplateCatalog;
import com.goldparser.template.TemplateEngineRegistry;
import com.goldparser.template.TemplateFilter;
import com.goldparser.template.TemplateSummary;
import com.goldparser.template.pebble.PebbleTemplateInfo;
import com.goldparser.template.pgt.PgtTemplateInfo;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** {@code skeleton}: generates source code from a compiled grammar and a program template. */
public final class SkeletonCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--output", "--eol", "--charset", "--conflicts", "--format",
            "--templates-dir", "--language", "--engine", "--system-version", "--file", "--markdown");
    private static final Set<String> FLAGS = Set.of("--info", "--list", "--minimize", "--gold");

    private static final String DEFAULT_TEMPLATES_DIR = "templates";
    private static final Set<String> LIST_OPTIONS = Set.of("--templates-dir", "--language", "--engine",
            "--system-version", "--file", "--markdown");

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
                       %s skeleton --info <template>
                       %s skeleton --list [--templates-dir <dir>] [filters] [--markdown <file>]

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
                  --format <name>        For a .grm grammar: cgt, egt or json. The compiled grammar is passed
                                         through that table format, so the template sees what a file of that
                                         format would hold (e.g. the property records of 'egt' with --gold).
                                         Default: the grammar as compiled.
                {{minimize}}
                {{gold}}
                  --info                 Show the template's description (name, language, engine, author, file
                                         extension, notes and, for .pgt, identifier settings; for .peb, where it
                                         was converted from) instead of generating anything. Takes only the
                                         template, a .pgt or .peb file. A .peb template is described by the
                                         '{# @field: value #}' comments at its top.
                  --list                 List the templates in the templates directory (all of them, unless
                                         filtered) as a table sorted by language, instead of generating anything.
                                         The filters and --markdown imply --list.
                  --templates-dir <dir>  Directory to list (default: templates)
                  --language <name>      Only templates for this language, e.g. 'C' (ignores case)
                  --engine <name>        Only templates for this engine, e.g. 'Kessels Engine'
                  --system-version <v>   Only templates for this engine system version, e.g. '1.0'
                  --file <text>          Only templates whose file name contains the text
                  --markdown <file>      Also write the listing to a Markdown table file, sorted by language
                  -h, --help             Show this help

                Exit codes: 0 success, 1 generation failed, 2 invalid usage.
                """.formatted(CommandLineRunner.PROGRAM, CommandLineRunner.PROGRAM, CommandLineRunner.PROGRAM,
                CommandLineRunner.PROGRAM,
                CommandLineRunner.PROGRAM,
                String.join(", ", engines.supportedExtensions().stream().map(e -> "." + e).toList()))
                .replace("{{minimize}}\n", GrammarSourceCompiler.MINIMIZE_HELP)
                .replace("{{gold}}\n", GrammarSourceCompiler.GOLD_HELP);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        if (parsed.flag("--info")) {
            return info(parsed, out);
        }
        if (parsed.flag("--list") || LIST_OPTIONS.stream().anyMatch(o -> parsed.value(o).isPresent())) {
            return list(parsed, out, err);
        }
        String lineBreak = lineBreak(parsed.value("--eol").orElse("platform"));
        Charset charset = charset(parsed.value("--charset").orElse("UTF-8"));
        List<String> files = parsed.requirePositionals("grammar file", "template file");
        Path grammarFile = Path.of(files.get(0));
        Path templateFile = Path.of(files.get(1));

        TemplateEngine engine = engines.forTemplate(templateFile).orElseThrow(() -> new UsageException(
                "No template engine handles '" + templateFile + "' (supported extensions: "
                        + String.join(", ", engines.supportedExtensions()) + ")"));
        SourceOptions source = SourceOptions.of(parsed, formats);
        CompiledGrammar grammar;
        try {
            grammar = loadGrammar(grammarFile, source);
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

    /** {@code --list} and its filters: prints the templates of a directory, and optionally writes them as Markdown. */
    private static int list(Arguments parsed, PrintStream out, PrintStream err) throws IOException {
        if (!parsed.positionals().isEmpty()) {
            throw new UsageException("--list takes no grammar or template, only options");
        }
        Path directory = Path.of(parsed.value("--templates-dir").orElse(DEFAULT_TEMPLATES_DIR));
        TemplateFilter filter = new TemplateFilter(parsed.value("--language").orElse(null),
                parsed.value("--engine").orElse(null), parsed.value("--system-version").orElse(null),
                parsed.value("--file").orElse(null));
        TemplateCatalog catalog = TemplateCatalog.scan(directory);
        catalog.problems().forEach(problem -> err.println("warning: skipped " + problem));
        List<TemplateSummary> templates = catalog.select(filter);

        if (templates.isEmpty()) {
            out.println("No templates match in " + directory);
        } else {
            out.println();
            out.print(TemplateListing.forScreen(templates).renderBoxed());
            out.println(templates.size() + (templates.size() == 1 ? " template" : " templates") + " in " + directory);
        }
        Optional<Path> markdown = parsed.value("--markdown").map(Path::of);
        if (markdown.isPresent()) {
            Files.writeString(markdown.get(), TemplateListing.forMarkdown(templates).renderMarkdown(), StandardCharsets.UTF_8);
            out.println("Wrote " + markdown.get());
        }
        return ExitCodes.OK;
    }

    /** {@code --info}: prints the description of a .pgt template or the header of a Pebble template. */
    private static int info(Arguments parsed, PrintStream out) throws IOException {
        Path template = Path.of(parsed.requirePositionals("template file").get(0));
        String name = template.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean pgt = name.endsWith(".pgt");
        if (!pgt && !name.endsWith(".peb") && !name.endsWith(".pebble")) {
            throw new UsageException("--info only works with .pgt and .peb files, not '" + template + "'");
        }
        if (!Files.isRegularFile(template)) {
            throw new IOException("Template file not found: " + template);
        }
        out.print((pgt ? PgtTemplateInfo.describe(template) : PebbleTemplateInfo.describe(template)).replace("\n", System.lineSeparator()));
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

    private CompiledGrammar loadGrammar(Path file, SourceOptions options) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("Grammar file not found: " + file);
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".grm")) {
            return compileSource(file, options);
        }
        options.requireNoneFor(file);
        try {
            return formats.load(file);
        } catch (IllegalArgumentException e) {
            throw new UsageException("'" + file + "' is neither a .grm source nor a compiled grammar ("
                    + String.join(", ", formats.supportedExtensions().stream().map(ext -> "." + ext).toList()) + ")");
        }
    }

    /** Compiles a .grm file in memory with the defaults of {@code compile}, adjusted by {@code options}. */
    private static CompiledGrammar compileSource(Path file, SourceOptions options) throws IOException {
        String source = TextFile.readSource(file);
        GrammarSourceCompiler compiler = new GrammarSourceCompiler(options.gold, options.minimize, options.conflicts);
        List<Diagnostic> diagnostics = new ArrayList<>();
        try {
            CompiledGrammar grammar = compiler.compile(source, GenerationListener.silent());
            return options.format == null ? grammar : TableFormats.throughFormat(grammar, options.format);
        } catch (GrammarSyntaxException e) {
            diagnostics.addAll(ParseDiagnostics.of(e));
        } catch (GrammarCompilationException e) {
            diagnostics.addAll(ParseDiagnostics.of(e));
        }
        throw new CompileFailure(new TextDiagnosticRenderer(file.toString(), source).render(diagnostics));
    }

    /** The options that shape how a .grm source is compiled; they mean nothing for an already compiled grammar. */
    private static final class SourceOptions {
        final ConflictResolutionStrategy conflicts;
        final boolean minimize;
        final boolean gold;
        final SerializationStrategy format;   // null: use the grammar as compiled
        private final boolean given;

        private SourceOptions(Arguments parsed, SerializationRegistry registry) {
            conflicts = GrammarSourceCompiler.conflictStrategy(parsed.value("--conflicts").orElse("strict"));
            minimize = parsed.flag("--minimize");
            gold = parsed.flag("--gold");
            format = parsed.value("--format")
                    .map(name -> TableFormats.forGold(TableFormats.named(registry, name), gold)).orElse(null);
            given = minimize || gold || format != null;
        }

        static SourceOptions of(Arguments parsed, SerializationRegistry registry) {
            return new SourceOptions(parsed, registry);
        }

        void requireNoneFor(Path compiledGrammar) {
            if (given) {
                throw new UsageException("--format, --minimize and --gold only apply to a .grm grammar, not to '"
                        + compiledGrammar + "'");
            }
        }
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
