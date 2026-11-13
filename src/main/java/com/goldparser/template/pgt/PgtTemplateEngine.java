package com.goldparser.template.pgt;

import com.goldparser.template.GeneratedFile;
import com.goldparser.template.GenerationRequest;
import com.goldparser.template.TemplateEngine;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * Engine for GOLD Parser "program templates" ({@code .pgt}): text files with {@code ##TAG} lines and
 * {@code %Variable%} references that expand into constants, case statements or table dumps for a grammar.
 * Templates are read as UTF-8, falling back to ISO-8859-1 for older files.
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
        PgtTemplate template = new PgtTemplateParser().parse(read(templateFile));
        Path output = request.resolveOutput(template.header().fileExtension());
        ScopeFactory scopes = new ScopeFactory(request.grammar(), output, request.clock());
        String content = new PgtRenderer(scopes, template.lineSeparator()).render(template);
        return new GeneratedFile(output, content);
    }

    private static String read(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }
}
