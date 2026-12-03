package com.goldparser.cli;

import java.util.ArrayList;
import java.util.List;

/** A table of text cells that renders as a boxed table for the terminal or as a Markdown table. */
final class TextTable {
    private final List<String> headers;
    private final List<List<String>> rows = new ArrayList<>();

    TextTable(String... headers) {
        this.headers = List.of(headers);
    }

    /** Adds a row with one cell per header. @return this */
    TextTable row(String... cells) {
        if (cells.length != headers.size()) {
            throw new IllegalArgumentException("Expected " + headers.size() + " cells, got " + cells.length);
        }
        rows.add(List.of(cells));
        return this;
    }

    /** @return the table drawn with box characters, every line ending with {@code \n} */
    String renderBoxed() {
        int[] width = new int[headers.size()];
        for (int c = 0; c < width.length; c++) {
            width[c] = headers.get(c).length();
            for (List<String> row : rows) {
                width[c] = Math.max(width[c], row.get(c).length());
            }
        }
        StringBuilder sb = new StringBuilder();
        border(sb, '┌', '┬', '┐', width);
        cells(sb, headers, width);
        border(sb, '├', '┼', '┤', width);
        rows.forEach(row -> cells(sb, row, width));
        border(sb, '└', '┴', '┘', width);
        return sb.toString();
    }

    /** @return the table as GitHub-flavoured Markdown, every line ending with {@code \n} */
    String renderMarkdown() {
        StringBuilder sb = new StringBuilder();
        markdownRow(sb, headers);
        sb.append('|').append(" --- |".repeat(headers.size())).append('\n');
        rows.forEach(row -> markdownRow(sb, row));
        return sb.toString();
    }

    private static void border(StringBuilder sb, char left, char middle, char right, int[] width) {
        sb.append(left);
        for (int c = 0; c < width.length; c++) {
            sb.append("─".repeat(width[c] + 2)).append(c < width.length - 1 ? middle : right);
        }
        sb.append('\n');
    }

    private static void cells(StringBuilder sb, List<String> cells, int[] width) {
        sb.append('│');
        for (int c = 0; c < width.length; c++) {
            sb.append(' ').append(cells.get(c)).append(" ".repeat(width[c] - cells.get(c).length())).append(" │");
        }
        sb.append('\n');
    }

    private static void markdownRow(StringBuilder sb, List<String> cells) {
        sb.append('|');
        for (String cell : cells) {
            sb.append(' ').append(cell.replace("|", "\\|")).append(" |");
        }
        sb.append('\n');
    }
}
