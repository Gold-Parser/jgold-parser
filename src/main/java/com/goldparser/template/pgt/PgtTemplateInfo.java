package com.goldparser.template.pgt;

import com.goldparser.template.TemplateFiles;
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
        StringBuilder sb = new StringBuilder();
        line(sb, "Template", h.name());
        line(sb, "Language", h.language());
        line(sb, "Engine", h.engineName());
        line(sb, "System version", h.systemVersion());
        line(sb, "Author", h.author());
        line(sb, "File extension", h.fileExtension());
        line(sb, "ID case", settings.idCase().name().replace("_", ""));
        line(sb, "ID separator", "'" + settings.idSeparator() + "'");
        line(sb, "Symbol prefix", "'" + settings.symbolPrefix() + "'");
        line(sb, "Rule prefix", "'" + settings.rulePrefix() + "'");
        sb.append("Notes:\n");
        String notes = h.notes().stripTrailing();
        if (!notes.isEmpty()) {
            for (String l : notes.split("\r?\n", -1)) {
                sb.append(l.isBlank() ? "" : "  " + l.stripTrailing()).append('\n');
            }
        }
        return sb.toString();
    }

    private static void line(StringBuilder sb, String label, String value) {
        String v = value == null ? "" : value.strip();
        sb.append(String.format("%-14s :", label)).append(v.isEmpty() ? "" : " " + v).append('\n');
    }
}
