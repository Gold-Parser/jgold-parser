package com.goldparser.template;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

/**
 * Contract for a template engine: something that turns a template file plus a compiled grammar into source
 * text. The engine owns everything specific to its template language (file encoding, syntax, variables); callers
 * depend only on this interface and obtain implementations from a {@link TemplateEngineRegistry}.
 *
 * <p>To support a new template language, implement this interface and register it.
 */
public interface TemplateEngine {

    /** @return a short, unique engine name, e.g. {@code "pgt"} */
    String name();

    /** @return the lower-case template file extensions this engine handles, without dots */
    Set<String> templateExtensions();

    /**
     * Applies a template to a grammar.
     *
     * @param templateFile the template to read
     * @param request      the grammar and the intended output location
     * @return the generated file (not yet written)
     * @throws IOException       if the template cannot be read
     * @throws TemplateException if the template is malformed or cannot be applied
     */
    GeneratedFile generate(Path templateFile, GenerationRequest request) throws IOException;
}
