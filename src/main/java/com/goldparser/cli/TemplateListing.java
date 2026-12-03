package com.goldparser.cli;

import com.goldparser.template.TemplateSummary;
import java.util.List;

/** Turns template summaries into tables: a compact one for the screen and a complete one for Markdown. */
final class TemplateListing {
    private TemplateListing() { }

    /** @return the table for the terminal: language, template, engine, version, extension and file */
    static TextTable forScreen(List<TemplateSummary> templates) {
        TextTable table = new TextTable("Language", "Template", "Engine", "Version", "Ext", "File");
        templates.forEach(t -> table.row(t.language(), t.name(), t.engine(), t.systemVersion(), t.fileExtension(),
                t.fileName()));
        return table;
    }

    /** @return the table for a Markdown file: the screen columns plus the author */
    static TextTable forMarkdown(List<TemplateSummary> templates) {
        TextTable table = new TextTable("Language", "Template", "Engine", "Version", "Author", "Ext", "File");
        templates.forEach(t -> table.row(t.language(), t.name(), t.engine(), t.systemVersion(), t.author(),
                t.fileExtension(), t.fileName()));
        return table;
    }
}
