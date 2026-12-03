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
        return read(templateText).render();
    }

    /**
     * @param templateText the text of a {@code .pgt} template
     * @return its header fields, identifier settings and notes
     * @throws com.goldparser.template.TemplateException if the template is malformed
     */
    public static TemplateInfo read(String templateText) {
        PgtTemplate template = new PgtTemplateParser().parse(templateText);
        TemplateHeader h = template.header();
        RenderSettings settings = template.headSettings();
        return new TemplateInfo()
                .field(TemplateInfo.NAME, h.name())
                .field(TemplateInfo.LANGUAGE, h.language())
                .field(TemplateInfo.ENGINE, h.engineName())
                .field(TemplateInfo.SYSTEM_VERSION, h.systemVersion())
                .field(TemplateInfo.AUTHOR, h.author())
                .field(TemplateInfo.FILE_EXTENSION, h.fileExtension())
                .field("ID case", settings.idCase().name().replace("_", ""))
                .field("ID separator", "'" + settings.idSeparator() + "'")
                .field("Symbol prefix", "'" + settings.symbolPrefix() + "'")
                .field("Rule prefix", "'" + settings.rulePrefix() + "'")
                .notes(h.notes());
    }
}
