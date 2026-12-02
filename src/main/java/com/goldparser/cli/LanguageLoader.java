package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.ParseDiagnostics;
import com.goldparser.engine.Position;
import com.goldparser.format.TextFile;
import com.goldparser.generator.GenerationListener;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.generator.GrammarCompiler;
import com.goldparser.generator.StrictConflictStrategy;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.io.SerializationStrategy;
import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads a language from a compiled table file ({@code .cgt}, {@code .egt}) or compiles it on the fly from a
 * grammar ({@code .grm}). Each file is loaded once per loader.
 */
final class LanguageLoader {
    private final SerializationRegistry formats;
    private final Map<Path, Language> loaded = new HashMap<>();

    /** @param formats the table formats that can be read */
    LanguageLoader(SerializationRegistry formats) {
        this.formats = formats;
    }

    /**
     * @param file a {@code .cgt}, {@code .egt} or {@code .grm} file
     * @return the language
     * @throws LanguageException if the file's content is not a usable language
     * @throws IOException      if the file cannot be read
     * @throws UsageException   if the file name does not say what kind of file it is
     */
    Language load(Path file) throws LanguageException, IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("cannot read language file " + file);
        }
        Language cached = loaded.get(file);
        if (cached == null) {
            cached = LanguageLocator.extensionOf(file).equals("grm") ? compile(file) : read(file);
            loaded.put(file, cached);
        }
        return cached;
    }

    private Language read(Path file) throws LanguageException, IOException {
        String extension = LanguageLocator.extensionOf(file);
        SerializationStrategy format = formats.forExtension(extension).orElseThrow(() -> new UsageException(
                "Cannot tell the kind of language file '" + file.getFileName() + "': name it .cgt, .egt or .grm"));
        try {
            return new Language(file, format.fromBytes(Files.readAllBytes(file)), List.of(), "");
        } catch (UncheckedIOException | IllegalArgumentException | IllegalStateException e) {
            String reason = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
            throw new LanguageException(file, "", List.of(Diagnostic.error("Not a valid language file: " + reason)));
        }
    }

    private Language compile(Path file) throws LanguageException, IOException {
        String source = TextFile.readSource(file);
        List<Diagnostic> warnings = new ArrayList<>();
        MetaLanguageParser parser = new MetaLanguageParser();
        try {
            GrammarDefinition definition = parser.parse(source);
            warnings.addAll(ParseDiagnostics.warnings(parser.warnings()));
            CompiledGrammar grammar = GrammarCompiler.builder()
                    .conflictStrategy(new StrictConflictStrategy())
                    .requireStartSymbol(true)
                    .listener(new WarningCollector(warnings))
                    .build()
                    .compile(definition);
            return new Language(file, grammar, warnings, source);
        } catch (GrammarSyntaxException e) {
            List<Diagnostic> all = new ArrayList<>(ParseDiagnostics.warnings(parser.warnings()));
            all.addAll(ParseDiagnostics.of(e));
            throw new LanguageException(file, source, all);
        } catch (GrammarCompilationException e) {
            List<Diagnostic> all = new ArrayList<>(warnings);
            all.addAll(ParseDiagnostics.of(e));
            throw new LanguageException(file, source, all);
        }
    }

    /** Gathers the compiler's warnings as diagnostics. */
    private record WarningCollector(List<Diagnostic> warnings) implements GenerationListener {
        @Override
        public void warning(String message) {
            warnings.add(Diagnostic.warning(message));
        }

        @Override
        public void warning(String message, Position start, Position end) {
            warnings.add(start == null ? Diagnostic.warning(message) : Diagnostic.warning(message, start, end));
        }
    }
}
