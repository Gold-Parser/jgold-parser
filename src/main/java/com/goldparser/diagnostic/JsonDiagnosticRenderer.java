package com.goldparser.diagnostic;

import com.goldparser.engine.Position;
import java.util.List;

/**
 * Renders diagnostics as one line of JSON for editors and IDEs:
 * <pre>
 * {"file":"calc.grm","diagnostics":[{"severity":"error","code":"conflict","message":"...","position":{"line":1,"column":3,"offset":2},
 *  "end":{"line":1,"column":4,"offset":3},"expected":["'('","Number"],"labels":[{"start":{...},"end":{...},
 *  "text":"...","primary":true}]}]}
 * </pre>
 * Lines and columns are one-based, offsets zero-based character offsets, and {@code end} is exclusive.
 * {@code position} and {@code end} are {@code null} for a diagnostic without a location; {@code code} is present only
 * for diagnostics that have one (the findings of {@code lint}).
 */
public final class JsonDiagnosticRenderer {
    private final String sourceName;

    /** @param sourceName the value of the {@code file} member, usually the file path */
    public JsonDiagnosticRenderer(String sourceName) {
        this.sourceName = sourceName;
    }

    /**
     * @param diagnostics what to render
     * @return a JSON object on a single line, without trailing newline
     */
    public String render(List<Diagnostic> diagnostics) {
        StringBuilder sb = new StringBuilder("{\"file\":").append(quote(sourceName)).append(",\"diagnostics\":[");
        for (int i = 0; i < diagnostics.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            diagnostic(sb, diagnostics.get(i));
        }
        return sb.append("]}").toString();
    }

    private static void diagnostic(StringBuilder sb, Diagnostic d) {
        sb.append("{\"severity\":").append(quote(d.severity().label()));
        if (d.code() != null) {
            sb.append(",\"code\":").append(quote(d.code()));
        }
        sb.append(",\"message\":").append(quote(d.message()))
                .append(",\"position\":");
        position(sb, d.position());
        sb.append(",\"end\":");
        position(sb, d.end());
        sb.append(",\"expected\":[");
        for (int i = 0; i < d.expected().size(); i++) {
            sb.append(i > 0 ? "," : "").append(quote(d.expected().get(i)));
        }
        sb.append("],\"labels\":[");
        for (int i = 0; i < d.labels().size(); i++) {
            Label l = d.labels().get(i);
            sb.append(i > 0 ? "," : "").append("{\"start\":");
            position(sb, l.start());
            sb.append(",\"end\":");
            position(sb, l.end());
            sb.append(",\"text\":").append(quote(l.text())).append(",\"primary\":").append(l.primary()).append('}');
        }
        sb.append("]}");
    }

    private static void position(StringBuilder sb, Position p) {
        if (p == null) {
            sb.append("null");
        } else {
            sb.append("{\"line\":").append(p.line()).append(",\"column\":").append(p.column())
                    .append(",\"offset\":").append(p.offset()).append('}');
        }
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
