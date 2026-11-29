package com.goldparser.diagnostic;

import com.goldparser.engine.ParseError;
import com.goldparser.engine.ParseResult;
import com.goldparser.engine.Position;
import com.goldparser.engine.Token;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.grammar.GrammarSyntaxException;
import java.util.ArrayList;
import java.util.List;

/** Turns the failures of this library into {@link Diagnostic}s. */
public final class ParseDiagnostics {
    private static final int MAX_EXPECTED_IN_LABEL = 4;

    private ParseDiagnostics() { }

    /**
     * @param result the outcome of a parse
     * @return one diagnostic per error; empty for an accepted input
     */
    public static List<Diagnostic> of(ParseResult result) {
        if (result instanceof ParseResult.Rejected r) {
            return r.errors().stream().map(ParseDiagnostics::of).toList();
        }
        return List.of();
    }

    /**
     * @param error a parse error
     * @return the diagnostic for it, with its expected terminals and marked spans
     */
    public static Diagnostic of(ParseError error) {
        return switch (error) {
            case ParseError.LexicalError e -> Diagnostic.error(e.message(), e.position(), e.end(), List.of())
                    .withLabels(List.of(Label.primary(e.position(), e.end(), "unrecognised input")));
            case ParseError.SyntaxError e -> syntax(e);
        };
    }

    private static Diagnostic syntax(ParseError.SyntaxError e) {
        Diagnostic d = Diagnostic.error(e.message(), e.position(), e.end(), e.expectedNames());
        Token previous = e.previous();
        if (e.expected().size() == 1 && previous != null && previous.end().line() < e.position().line()) {
            // Something is missing after the previous token, which ended on an earlier line: point there.
            Position after = previous.end();
            return d.withLabels(List.of(
                    Label.primary(after, after, "help: " + insertion(e)),
                    Label.secondary(e.position(), e.end(),
                            e.atEndOfInput() ? "unexpected end of input" : "unexpected token")));
        }
        return d.withLabels(List.of(Label.primary(e.position(), e.end(), foundLabel(e))));
    }

    private static String insertion(ParseError.SyntaxError e) {
        String shown = e.expectedNames().get(0);
        boolean literal = shown.startsWith("'");
        return literal ? "add `" + shown.substring(1, shown.length() - 1) + "` here" : "add " + shown + " here";
    }

    private static String foundLabel(ParseError.SyntaxError e) {
        List<String> names = e.expectedNames();
        if (names.isEmpty() || names.size() > MAX_EXPECTED_IN_LABEL) {
            return e.atEndOfInput() ? "unexpected end of input" : "unexpected token";
        }
        String list = names.size() == 1 ? names.get(0)
                : String.join(", ", names.subList(0, names.size() - 1)) + " or " + names.get(names.size() - 1);
        return "expected " + list;
    }

    /**
     * @param e a grammar (.grm) syntax failure
     * @return one diagnostic per problem it holds
     */
    public static List<Diagnostic> of(GrammarSyntaxException e) {
        List<Diagnostic> out = new ArrayList<>();
        for (GrammarSyntaxException.Problem p : e.problems()) {
            if (p.start() == null) {
                out.add(Diagnostic.error(p.message()));
            } else if (p.expected().isEmpty()) {
                out.add(Diagnostic.error(p.message(), p.start(), p.end(), List.of()));
            } else {
                out.add(missingToken(p));
            }
        }
        return out;
    }

    /** "expected `;`, found `println`": the help label goes after the previous token, the found token is marked. */
    private static Diagnostic missingToken(GrammarSyntaxException.Problem p) {
        List<String> names = p.expected().stream().map(n -> "'" + n + "'").toList();
        Diagnostic d = Diagnostic.error(p.message(), p.start(), p.end(), names);
        boolean atEnd = p.start().equals(p.end());   // nothing follows: the file ended
        if (p.expected().size() == 1 && p.insertAt() != null) {
            Position at = p.insertAt();
            List<Label> labels = new ArrayList<>();
            labels.add(Label.primary(at, at, "help: add `" + p.expected().get(0) + "` here"));
            if (!atEnd) {
                labels.add(Label.secondary(p.start(), p.end(), "unexpected token"));
            }
            return d.withLabels(labels);
        }
        String list = p.expected().stream().map(n -> "`" + n + "`").collect(java.util.stream.Collectors.joining(" or "));
        return d.withLabels(List.of(Label.primary(p.start(), p.end(), "expected " + list)));
    }

    /**
     * @param e a grammar compilation failure
     * @return one diagnostic per problem, located where the grammar source is known
     */
    public static List<Diagnostic> of(GrammarCompilationException e) {
        return e.details().stream().map(p -> {
            if (p.start() == null) {
                return Diagnostic.error(p.message());
            }
            Diagnostic d = Diagnostic.error(p.message(), p.start(), p.end(), List.of());
            return p.labels().isEmpty() ? d : d.withLabels(p.labels().stream()
                    .map(m -> new Label(m.start(), m.end(), m.text(), m.primary())).toList());
        }).toList();
    }

    /**
     * @param warnings warnings of the grammar parser
     * @return one warning diagnostic per entry
     */
    public static List<Diagnostic> warnings(List<GrammarSyntaxException.Problem> warnings) {
        return warnings.stream().map(p -> p.start() == null ? Diagnostic.warning(p.message())
                : new Diagnostic(Severity.WARNING, p.message(), p.start(), p.end(), List.of(), List.of())).toList();
    }
}
