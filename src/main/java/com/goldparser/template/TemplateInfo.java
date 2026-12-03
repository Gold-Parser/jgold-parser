package com.goldparser.template;

import java.util.ArrayList;
import java.util.List;

/**
 * What {@code skeleton --info} shows about a template, independent of the template language: labelled fields in
 * display order and the notes. Engines build it from their own header format.
 */
public final class TemplateInfo {
    /** Labels of the fields every template description has. */
    public static final String NAME = "Template";
    public static final String LANGUAGE = "Language";
    public static final String ENGINE = "Engine";
    public static final String SYSTEM_VERSION = "System version";
    public static final String AUTHOR = "Author";
    public static final String FILE_EXTENSION = "File extension";

    private static final String FIELD_FORMAT = "%-14s :";

    private final List<String[]> fields = new ArrayList<>();
    private String notes = "";

    /** Adds a field; an empty or {@code null} value is shown as a bare label. @return this */
    public TemplateInfo field(String label, String value) {
        fields.add(new String[] {label, value == null ? "" : value.strip()});
        return this;
    }

    /** @return the value of the field with this label, empty if it is absent or has no value */
    public String get(String label) {
        for (String[] f : fields) {
            if (f[0].equals(label)) {
                return f[1];
            }
        }
        return "";
    }

    /** Sets the notes, lines separated by {@code \n} or {@code \r\n}. @return this */
    public TemplateInfo notes(String text) {
        notes = text == null ? "" : text;
        return this;
    }

    /** @return the fields and notes, one per line, each line ending with {@code \n} */
    public String render() {
        StringBuilder sb = new StringBuilder();
        for (String[] f : fields) {
            sb.append(String.format(FIELD_FORMAT, f[0])).append(f[1].isEmpty() ? "" : " " + f[1]).append('\n');
        }
        sb.append("Notes:\n");
        String trimmed = notes.stripTrailing();
        if (!trimmed.isEmpty()) {
            for (String l : trimmed.split("\r?\n", -1)) {
                sb.append(l.isBlank() ? "" : "  " + l.stripTrailing()).append('\n');
            }
        }
        return sb.toString();
    }
}
