package com.goldparser.template;

import java.nio.file.Path;

/**
 * The fields of a template's header that identify it in a listing.
 *
 * @param file          the template file
 * @param name          template name
 * @param language      target language
 * @param engine        engine the generated code is written for
 * @param systemVersion version of the engine system
 * @param author        author
 * @param fileExtension extension of the generated file, without a dot
 */
public record TemplateSummary(Path file, String name, String language, String engine, String systemVersion,
                              String author, String fileExtension) {

    /** @return the summary of a described template */
    public static TemplateSummary of(Path file, TemplateInfo info) {
        return new TemplateSummary(file, info.get(TemplateInfo.NAME), info.get(TemplateInfo.LANGUAGE),
                info.get(TemplateInfo.ENGINE), info.get(TemplateInfo.SYSTEM_VERSION), info.get(TemplateInfo.AUTHOR),
                info.get(TemplateInfo.FILE_EXTENSION));
    }

    /** @return the file name of the template */
    public String fileName() {
        return file.getFileName().toString();
    }
}
