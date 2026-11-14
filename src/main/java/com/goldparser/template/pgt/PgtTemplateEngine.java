package com.goldparser.template.pgt;

import com.goldparser.template.GeneratedFile;
import com.goldparser.template.GenerationRequest;
import com.goldparser.template.TemplateEngine;
import com.goldparser.template.TemplateFiles;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

/**
 * Engine for GOLD Parser "program templates" ({@code .pgt}): text files with {@code ##TAG} lines and
 * {@code %Variable%} references that expand into constants, case statements or table dumps for a grammar.
 * Templates are read with {@link TemplateFiles#readText}.
 */
public final class PgtTemplateEngine implements TemplateEngine {

    @Override
    public String name() {
        return "pgt";
    }

    @Override
    public Set<String> templateExtensions() {
        return Set.of("pgt");
    }

    @Override
    public GeneratedFile generate(Path templateFile, GenerationRequest request) throws IOException {
        PgtTemplate template = new PgtTemplateParser().parse(TemplateFiles.readText(templateFile));
        Path output = request.resolveOutput(template.header().fileExtension());
        ScopeFactory scopes = new ScopeFactory(request.grammar(), output, request.clock());
        String content = new PgtRenderer(scopes, template.lineSeparator()).render(template);
        return new GeneratedFile(output, content);
    }
}
