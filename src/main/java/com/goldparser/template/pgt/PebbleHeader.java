package com.goldparser.template.pgt;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Writes the descriptive fields of a {@link TemplateHeader} as Pebble comments, one {@code {# @field: value #}} per
 * line ({@code @notes} once per line of the notes), so that tools can read them without rendering the template.
 */
final class PebbleHeader {
    /** Settings whose empty value is meaningful (no separator, no prefix) and so is written. */
    private static final Set<String> KEEP_EMPTY = Set.of("id-separator", "symbol-prefix", "rule-prefix");

    private PebbleHeader() { }

    /**
     * @param header      the header fields; empty ones are left out
     * @param settings    the identifier settings made in the template's head, written as {@code @id-*} fields
     * @param sourceName  where the template was converted from, or empty
     * @param newline     line terminator to write
     * @return the comment lines, each ending with {@code newline}
     */
    static String render(TemplateHeader header, RenderSettings settings, String sourceName, String newline) {
        List<String[]> fields = new ArrayList<>();
        fields.add(new String[] {"template-name", header.name()});
        fields.add(new String[] {"language", header.language()});
        fields.add(new String[] {"engine-name", header.engineName()});
        fields.add(new String[] {"system-version", header.systemVersion()});
        fields.add(new String[] {"author", header.author()});
        fields.add(new String[] {"file-extension", header.fileExtension()});
        for (String line : header.notes().split("\r?\n")) {
            fields.add(new String[] {"notes", line});
        }
        fields.add(new String[] {"id-case", settings.idCase().name().replace("_", "")});
        fields.add(new String[] {"id-separator", settings.idSeparator()});
        fields.add(new String[] {"symbol-prefix", settings.symbolPrefix()});
        fields.add(new String[] {"rule-prefix", settings.rulePrefix()});
        fields.add(new String[] {"converted-from", sourceName});

        StringBuilder out = new StringBuilder();
        for (String[] field : fields) {
            String value = field[1].strip();
            if (!value.isEmpty() || KEEP_EMPTY.contains(field[0])) {
                out.append("{# @").append(field[0]).append(": ").append(value.replace("#}", "# }"))
                        .append(" #}").append(newline);
            }
        }
        return out.toString();
    }
}
