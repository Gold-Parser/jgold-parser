package com.goldparser.diagnostic;

import com.goldparser.engine.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/**
 * Renders diagnostics as text with the offending source lines underlined, in the style of rustc:
 * <pre>
 * error: Unexpected /: '/'. Expected: '(', '-', Number.
 *  --&gt; calc.txt:1:3
 *   |
 * 1 | 1 / 2
 *   |   ^ expected '(', '-' or Number
 * </pre>
 */
public final class TextDiagnosticRenderer {
    private static final int TAB_WIDTH = 4;

    private final String sourceName;
    private final List<String> lines;

    /**
     * @param sourceName the name shown after {@code -->}, usually the file path
     * @param source     the text the diagnostics' positions refer to
     */
    public TextDiagnosticRenderer(String sourceName, CharSequence source) {
        this.sourceName = sourceName;
        this.lines = splitLines(source);
    }

    /**
     * @param diagnostics what to render
     * @return the rendered text, a blank line between diagnostics, plus a closing line such as {@code 2 Error(s), 1 Warning(s)}
     */
    public String render(List<Diagnostic> diagnostics) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < diagnostics.size(); i++) {
            sb.append(i > 0 ? "\n" : "").append(render(diagnostics.get(i)));
        }
        if (!diagnostics.isEmpty()) {
            long errors = diagnostics.stream().filter(d -> d.severity() == Severity.ERROR).count();
            sb.append('\n').append(errors).append(" Error(s), ").append(diagnostics.size() - errors)
                    .append(" Warning(s)\n");
        }
        return sb.toString();
    }

    /**
     * @param d one diagnostic
     * @return its rendering, ending with a newline
     */
    public String render(Diagnostic d) {
        StringBuilder sb = new StringBuilder();
        String[] message = d.message().split("\n", -1);
        sb.append(d.severity().label());
        if (d.code() != null) {
            sb.append('[').append(d.code()).append(']');
        }
        sb.append(": ").append(message[0]).append('\n');
        List<Label> labels = d.effectiveLabels();
        if (!d.hasLocation()) {
            for (int i = 1; i < message.length; i++) {
                sb.append("  ").append(message[i].strip()).append('\n');
            }
            return sb.toString();
        }

        TreeMap<Integer, List<Label>> byLine = new TreeMap<>();
        for (Label l : labels) {
            if (l.start().line() >= 1 && l.start().line() <= lines.size()) {
                byLine.computeIfAbsent(l.start().line(), k -> new ArrayList<>()).add(l);
            }
        }
        int lastShown = byLine.isEmpty() ? d.position().line() : byLine.lastKey();
        int width = String.valueOf(Math.max(lastShown, d.position().line())).length();
        String pad = " ".repeat(width);

        Position arrow = labels.stream().filter(Label::primary).map(Label::start).findFirst().orElse(d.position());
        sb.append(pad).append("--> ").append(sourceName).append(':').append(arrow.line()).append(':')
                .append(arrow.column()).append('\n');
        if (byLine.isEmpty()) {
            return sb.toString();
        }
        sb.append(pad).append(" |\n");
        int previous = -1;
        for (var entry : byLine.entrySet()) {
            int line = entry.getKey();
            if (previous > 0 && line - previous == 2) {
                sourceLine(sb, width, previous + 1);
            } else if (previous > 0 && line - previous > 2) {
                sb.append("...\n");
            }
            sourceLine(sb, width, line);
            markers(sb, pad, line, entry.getValue());
            previous = line;
        }
        for (int i = 1; i < message.length; i++) {
            sb.append(pad).append(" = ").append(message[i].strip()).append('\n');
        }
        return sb.toString();
    }

    private void sourceLine(StringBuilder sb, int width, int line) {
        String text = expandTabs(lines.get(line - 1));
        sb.append(String.format("%" + width + "d |", line));
        if (!text.isEmpty()) {
            sb.append(' ').append(text);
        }
        sb.append('\n');
    }

    /** The underline row, plus one row pair per further label that has text. */
    private void markers(StringBuilder sb, String pad, int line, List<Label> onLine) {
        List<Label> sorted = new ArrayList<>(onLine);
        sorted.sort(Comparator.comparingInt((Label l) -> l.start().column()));
        String source = lines.get(line - 1);
        StringBuilder marks = new StringBuilder();
        for (Label l : sorted) {
            int from = displayColumn(source, l.start().column());
            int to = l.end().line() == line ? displayColumn(source, l.end().column())
                    : displayColumn(source, source.length() + 1);
            int len = Math.max(1, to - from);
            while (marks.length() < from - 1) {
                marks.append(' ');
            }
            char c = l.primary() ? '^' : '-';
            for (int k = 0; k < len; k++) {
                if (marks.length() >= from - 1 + k + 1) {
                    marks.setCharAt(from - 1 + k, c);
                } else {
                    marks.append(c);
                }
            }
        }
        Label last = sorted.get(sorted.size() - 1);
        sb.append(pad).append(" |");
        if (marks.length() > 0) {
            sb.append(' ').append(marks);
        }
        if (!last.text().isEmpty()) {
            sb.append(' ').append(last.text());
        }
        sb.append('\n');
        for (int i = sorted.size() - 2; i >= 0; i--) {
            Label l = sorted.get(i);
            if (l.text().isEmpty()) {
                continue;
            }
            int col = displayColumn(source, l.start().column()) - 1;
            sb.append(pad).append(" | ").append(" ".repeat(col)).append("|\n");
            sb.append(pad).append(" | ").append(" ".repeat(col)).append(l.text()).append('\n');
        }
    }

    /** 1-based display column of the character at 1-based source {@code column}, with tabs expanded. */
    private static int displayColumn(String line, int column) {
        int shown = 1;
        for (int i = 0; i < column - 1 && i < line.length(); i++) {
            shown += line.charAt(i) == '\t' ? TAB_WIDTH : 1;
        }
        return shown + Math.max(0, column - 1 - line.length());
    }

    private static String expandTabs(String line) {
        return line.replace("\t", " ".repeat(TAB_WIDTH));
    }

    private static List<String> splitLines(CharSequence source) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\n' || (c == '\r' && (i + 1 >= source.length() || source.charAt(i + 1) != '\n'))) {
                out.add(cur.toString());
                cur.setLength(0);
            } else if (c != '\r') {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }
}
