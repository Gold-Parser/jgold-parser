package com.goldparser.template.pgt;

import com.goldparser.template.TemplateFiles;
import com.goldparser.template.TemplateInfo;
import java.io.IOException;
import java.nio.file.Path;

/** A human-readable description of a program template (.pgt): its header fields and its notes. */
public final class PgtTemplateInfo {
    private PgtTemplateInfo() { }

    /**
     * @param file a {@code .pgt} template
     * @return the description, see {@link #describe(String)}
     * @throws IOException if the file cannot be read
     * @throws com.goldparser.template.TemplateException if the template is malformed
     */
    public static String describe(Path file) throws IOException {
        return describe(TemplateFiles.readText(file));
    }

    /**
     * @param templateText the text of a {@code .pgt} template
     * @return header fields (name, language, engine, version, author, file extension, identifier settings set
     *         before the first output line) and notes, one per line, each line ending with {@code \n}
     * @throws com.goldparser.template.TemplateException if the template is malformed
     */
    public static String describe(String templateText) {
        PgtTemplate template = new PgtTemplateParser().parse(templateText);
        TemplateHeader h = template.header();
        RenderSettings settings = RenderSettings.defaults();
        for (PgtTemplate.Node node : template.body()) {   // the settings in the template's head, before its text
            if (node instanceof PgtTemplate.SettingDirective s) {
                settings = settings.with(s.setting(), s.value());
            } else {
                break;
            }
        }
        return new TemplateInfo()
                .field("Template", h.name())
                .field("Language", h.language())
                .field("Engine", h.engineName())
                .field("System version", h.systemVersion())
                .field("Author", h.author())
                .field("File extension", h.fileExtension())
                .field("ID case", settings.idCase().name().replace("_", ""))
                .field("ID separator", "'" + settings.idSeparator() + "'")
                .field("Symbol prefix", "'" + settings.symbolPrefix() + "'")
                .field("Rule prefix", "'" + settings.rulePrefix() + "'")
                .notes(h.notes())
                .render();
    }
}
