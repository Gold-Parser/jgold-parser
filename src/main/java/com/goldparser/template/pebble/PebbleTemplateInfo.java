package com.goldparser.template.pebble;

import com.goldparser.template.TemplateFiles;
import com.goldparser.template.TemplateInfo;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the description of a Pebble template from its header: the leading lines of the form
 * {@code {# @field: value #}} (fields {@code template-name}, {@code language}, {@code engine-name},
 * {@code system-version}, {@code author}, {@code file-extension}, {@code notes} once per line,
 * {@code id-case}, {@code id-separator}, {@code symbol-prefix}, {@code rule-prefix} and {@code converted-from}). The template is not rendered.
 */
public final class PebbleTemplateInfo {
    private static final Pattern HEADER_LINE = Pattern.compile("^\\{#\\s*@([\\w-]+):(.*?)\\s*#}\\s*$");

    private PebbleTemplateInfo() { }

    /**
     * @param file a {@code .peb} template
     * @return the description, see {@link #describe(String)}
     * @throws IOException if the file cannot be read
     */
    public static String describe(Path file) throws IOException {
        return describe(TemplateFiles.readText(file));
    }

    /**
     * @param templateText the text of a Pebble template
     * @return its header fields and notes, one per line, each line ending with {@code \n}
     */
    public static String describe(String templateText) {
        return read(templateText).render();
    }

    /**
     * @param templateText the text of a Pebble template
     * @return its header fields and notes
     */
    public static TemplateInfo read(String templateText) {
        Map<String, String> fields = new java.util.HashMap<>();
        List<String> notes = new ArrayList<>();
        for (String line : templateText.split("\r?\n")) {
            if (line.isBlank()) {
                continue;
            }
            Matcher m = HEADER_LINE.matcher(line.strip());
            if (!m.matches()) {
                break;   // the header ends with the first line that is not a field
            }
            String value = m.group(2).strip();
            if (m.group(1).equals("notes")) {
                notes.add(value);
            } else {
                fields.putIfAbsent(m.group(1), value);
            }
        }
        return new TemplateInfo()
                .field(TemplateInfo.NAME, fields.get("template-name"))
                .field(TemplateInfo.LANGUAGE, fields.get("language"))
                .field(TemplateInfo.ENGINE, fields.get("engine-name"))
                .field(TemplateInfo.SYSTEM_VERSION, fields.get("system-version"))
                .field(TemplateInfo.AUTHOR, fields.get("author"))
                .field(TemplateInfo.FILE_EXTENSION, fields.get("file-extension"))
                .field("ID case", fields.get("id-case"))
                .field("ID separator", quoted(fields.get("id-separator")))
                .field("Symbol prefix", quoted(fields.get("symbol-prefix")))
                .field("Rule prefix", quoted(fields.get("rule-prefix")))
                .field("Converted from", fields.get("converted-from"))
                .notes(String.join("\n", notes));
    }

    /** Shown in quotes like the {@code .pgt} description does; absent stays absent. */
    private static String quoted(String value) {
        return value == null ? null : "'" + value + "'";
    }
}
