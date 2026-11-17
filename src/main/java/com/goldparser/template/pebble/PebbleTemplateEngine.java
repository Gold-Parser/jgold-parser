package com.goldparser.template.pebble;

import com.goldparser.template.GeneratedFile;
import com.goldparser.template.GenerationRequest;
import com.goldparser.template.TemplateEngine;
import com.goldparser.template.TemplateException;
import com.goldparser.template.TemplateFiles;
import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.error.PebbleException;
import io.pebbletemplates.pebble.loader.StringLoader;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Code generation with the Pebble template language. The template sees the data described in
 * {@link PebbleModel} and the naming filters of {@link GoldPebbleExtension}.
 *
 * <p>The output extension comes from the template's file name: {@code Constants.java.peb} produces
 * {@code <grammar>.java}; a template named just {@code notes.peb} produces {@code <grammar>.txt}.
 *
 * <p>Auto-escaping is off (the output is source code, not HTML) and strict variables are on, so a misspelled
 * variable fails with its line number instead of printing nothing. As in Pebble generally, the newline right
 * after a block tag such as {@code {% for ... %}} is not output.
 */
public final class PebbleTemplateEngine implements TemplateEngine {
    private final PebbleEngine pebble = new PebbleEngine.Builder()
            .loader(new StringLoader())
            .extension(new GoldPebbleExtension())
            .autoEscaping(false)
            .strictVariables(true)
            .cacheActive(false)
            .build();

    @Override
    public String name() {
        return "pebble";
    }

    @Override
    public Set<String> templateExtensions() {
        return Set.of("peb", "pebble");
    }

    @Override
    public GeneratedFile generate(Path templateFile, GenerationRequest request) throws IOException {
        String source = TemplateFiles.readText(templateFile);
        Path output = request.resolveOutput(outputExtension(templateFile.getFileName().toString()));
        try {
            StringWriter out = new StringWriter();
            pebble.getTemplate(source).evaluate(out, PebbleModel.create(request.grammar(), output, request.clock()));
            return new GeneratedFile(output, ColumnMarkers.resolve(out.toString()));
        } catch (PebbleException e) {
            throw new TemplateException(templateFile.getFileName() + ": " + e.getMessage());
        }
    }

    /**
     * @param templateFileName e.g. {@code Constants.java.peb}
     * @return {@code "java"}; {@code "txt"} when the name carries no second extension
     */
    static String outputExtension(String templateFileName) {
        String withoutTemplateExtension = templateFileName.substring(0, templateFileName.lastIndexOf('.'));
        int dot = withoutTemplateExtension.lastIndexOf('.');
        return dot < 0 || dot == withoutTemplateExtension.length() - 1
                ? "txt" : withoutTemplateExtension.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
