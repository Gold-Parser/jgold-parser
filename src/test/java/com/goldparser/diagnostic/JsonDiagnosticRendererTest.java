package com.goldparser.diagnostic;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.engine.Position;
import com.goldparser.testing.MiniTest;
import java.util.List;

/** JSON rendering of diagnostics for IDEs. */
public final class JsonDiagnosticRendererTest {
    private JsonDiagnosticRendererTest() { }

    private static Position at(int offset, int line, int column) {
        return new Position(offset, line, column);
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("JSON diagnostic renderer");
        t.test("renders file, severity, message, range and expected list", () -> {
            Diagnostic d = Diagnostic.error("bad", at(2, 1, 3), at(3, 1, 4), List.of("'('", "Number"));
            eq("{\"file\":\"calc.txt\",\"diagnostics\":[{\"severity\":\"error\",\"message\":\"bad\","
                    + "\"position\":{\"line\":1,\"column\":3,\"offset\":2},"
                    + "\"end\":{\"line\":1,\"column\":4,\"offset\":3},"
                    + "\"expected\":[\"'('\",\"Number\"],\"labels\":[]}]}",
                    new JsonDiagnosticRenderer("calc.txt").render(List.of(d)));
        });
        t.test("a diagnostic without location has null position and end", () -> {
            String json = new JsonDiagnosticRenderer("f").render(List.of(Diagnostic.warning("w")));
            check(json.contains("\"severity\":\"warning\"") && json.contains("\"position\":null,\"end\":null"), json);
        });
        t.test("labels are included with their span, text and primary flag", () -> {
            Diagnostic d = Diagnostic.error("bad", at(2, 1, 3), at(3, 1, 4), List.of())
                    .withLabels(List.of(Label.secondary(at(2, 1, 3), at(3, 1, 4), "ctx")));
            check(new JsonDiagnosticRenderer("f").render(List.of(d)).contains(
                    "\"labels\":[{\"start\":{\"line\":1,\"column\":3,\"offset\":2},"
                            + "\"end\":{\"line\":1,\"column\":4,\"offset\":3},\"text\":\"ctx\",\"primary\":false}]"),
                    "label");
        });
        t.test("quotes, backslashes, newlines and control characters are escaped", () -> {
            String json = new JsonDiagnosticRenderer("a\\b").render(
                    List.of(Diagnostic.error("say \"hi\"\nnow\u0001")));
            check(json.contains("\"file\":\"a\\\\b\""), json);
            check(json.contains("\"message\":\"say \\\"hi\\\"\\nnow\\u0001\""), json);
        });
        t.test("no diagnostics give an empty array", () -> {
            eq("{\"file\":\"f\",\"diagnostics\":[]}", new JsonDiagnosticRenderer("f").render(List.of()));
        });
        t.test("several diagnostics are separated by commas on one line", () -> {
            String json = new JsonDiagnosticRenderer("f").render(List.of(Diagnostic.error("a"), Diagnostic.error("b")));
            check(!json.contains("\n") && json.contains("},{\"severity\""), json);
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
