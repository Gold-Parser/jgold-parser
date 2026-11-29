package com.goldparser.diagnostic;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.engine.Position;
import com.goldparser.testing.MiniTest;
import java.util.List;

/** The Diagnostic value object. */
public final class DiagnosticModelTest {
    private static final Position FROM = new Position(2, 1, 3);
    private static final Position TO = new Position(3, 1, 4);

    private DiagnosticModelTest() { }

    private static void refused(Runnable r) {
        try {
            r.run();
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // fine
        }
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("Diagnostic model");
        t.test("holds position, expected list and message", () -> {
            Diagnostic d = Diagnostic.error("bad", FROM, TO, List.of("'('", "Number"));
            eq("bad", d.message());
            eq(FROM, d.position());
            eq(List.of("'('", "Number"), d.expected());
            eq(Severity.ERROR, d.severity());
        });
        t.test("an error without a location has no position", () -> {
            Diagnostic d = Diagnostic.error("bad");
            check(!d.hasLocation(), "no location");
            eq(null, d.position());
            eq(null, d.end());
        });
        t.test("a warning has the warning severity", () -> {
            eq("warning", Diagnostic.warning("hmm").severity().label());
        });
        t.test("position and end must be given together", () -> {
            refused(() -> new Diagnostic(Severity.ERROR, "x", FROM, null, List.of(), List.of()));
        });
        t.test("a message is required", () -> {
            refused(() -> new Diagnostic(Severity.ERROR, null, null, null, List.of(), List.of()));
        });
        t.test("the expected list is copied defensively", () -> {
            java.util.ArrayList<String> mutable = new java.util.ArrayList<>(List.of("a"));
            Diagnostic d = Diagnostic.error("x", FROM, TO, mutable);
            mutable.add("b");
            eq(List.of("a"), d.expected());
        });
        t.test("without labels the whole span is the primary label", () -> {
            List<Label> labels = Diagnostic.error("x", FROM, TO, List.of()).effectiveLabels();
            eq(1, labels.size());
            check(labels.get(0).primary(), "primary");
            eq(FROM, labels.get(0).start());
            eq(TO, labels.get(0).end());
        });
        t.test("a diagnostic without location has no effective labels", () -> {
            check(Diagnostic.error("x").effectiveLabels().isEmpty(), "no labels");
        });
        t.test("withLabels replaces the labels and keeps the rest", () -> {
            Diagnostic d = Diagnostic.error("x", FROM, TO, List.of("a"))
                    .withLabels(List.of(Label.secondary(FROM, TO, "ctx")));
            eq("ctx", d.labels().get(0).text());
            eq(List.of("a"), d.expected());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
