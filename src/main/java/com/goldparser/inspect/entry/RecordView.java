package com.goldparser.inspect.entry;

import java.util.List;

/**
 * How a record appears in a report.
 *
 * @param title the line of the record in a tree, with its index
 * @param label the same without the index, for pairing records and naming them in a comparison
 * @param lines the detail lines below the title
 */
public record RecordView(String title, String label, List<String> lines) {
    /** Copies {@code lines}. */
    public RecordView {
        lines = List.copyOf(lines);
    }

    /**
     * @param title the title, also used as the label
     * @param lines the detail lines
     * @return a view whose label is its title
     */
    public static RecordView of(String title, List<String> lines) {
        return new RecordView(title, title, lines);
    }
}
