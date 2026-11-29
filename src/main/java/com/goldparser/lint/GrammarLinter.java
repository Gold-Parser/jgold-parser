package com.goldparser.lint;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.Label;
import com.goldparser.diagnostic.Severity;
import com.goldparser.generator.Conflict;
import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Looks for likely mistakes in a compiled grammar. With a {@link SourceMap} (a {@code .grm}) findings carry the
 * place in the source; without one (a {@code .cgt}) they are plain messages.
 */
public final class GrammarLinter {
    private final CompiledGrammar g;
    private final SourceMap source;
    private final List<GrammarCompilationException.Problem> conflicts;
    private final Set<LintCheck> skipped;
    private final GrammarFacts f;
    private final List<Diagnostic> out = new ArrayList<>();

    /**
     * @param grammar   the compiled grammar (its table may have had conflicts settled)
     * @param definition the grammar source the table came from, or {@code null} for a table read from a file
     * @param conflicts the unresolved conflicts of the grammar, as the strict compiler reported them (empty for a
     *                  table read from a file)
     * @param skipped   checks not to run
     */
    public GrammarLinter(CompiledGrammar grammar, com.goldparser.grammar.GrammarDefinition definition,
                         List<GrammarCompilationException.Problem> conflicts, Set<LintCheck> skipped) {
        this.g = grammar;
        this.source = definition == null ? null : new SourceMap(definition);
        this.conflicts = conflicts;
        this.skipped = skipped;
        this.f = new GrammarFacts(grammar);
    }

    /** @return the findings, in source order (those without a location last, in the order of the checks) */
    public List<Diagnostic> run() {
        if (!skipped.contains(LintCheck.UNUSED_TERMINAL)) {
            unusedTerminals();
        }
        if (!skipped.contains(LintCheck.UNREACHABLE)) {
            unreachable();
        }
        if (!skipped.contains(LintCheck.NON_PRODUCTIVE)) {
            nonProductive();
        }
        if (!skipped.contains(LintCheck.LEFT_RECURSION)) {
            leftRecursion();
        }
        if (!skipped.contains(LintCheck.NEVER_REDUCED)) {
            neverReduced();
        }
        if (!skipped.contains(LintCheck.CONFLICT) && source != null) {
            conflicts();
        }
        List<Diagnostic> sorted = new ArrayList<>(out);
        sorted.sort(Comparator.comparingInt(d -> d.hasLocation() ? d.position().offset() : Integer.MAX_VALUE));
        return sorted;
    }

    // ----- helpers -------------------------------------------------------------------------------------------

    private String name(int symbol) {
        return g.symbol(symbol).displayName();
    }

    private void add(LintCheck check, Severity severity, String message, SourceMap.Span span, String label) {
        add(check, severity, message, span == null ? List.of()
                : List.of(Label.primary(span.start(), span.end(), label)));
    }

    private void add(LintCheck check, Severity severity, String message, List<Label> labels) {
        Label primary = labels.stream().filter(Label::primary).findFirst().orElse(null);
        Diagnostic d = primary == null
                ? new Diagnostic(severity, message, null, null, List.of(), List.of(), check.id())
                : new Diagnostic(severity, message, primary.start(), primary.end(), List.of(), labels, check.id());
        out.add(d);
    }

    private int firstProduction(int head) {
        for (Production p : g.productions()) {
            if (p.head() == head) {
                return p.index();
            }
        }
        return -1;
    }

    // ----- checks --------------------------------------------------------------------------------------------

    private void unusedTerminals() {
        Set<Integer> used = new HashSet<>();
        g.productions().forEach(p -> used.addAll(p.body()));
        for (Symbol s : g.symbols()) {
            if (s.kind() == SymbolKind.TERMINAL && !used.contains(s.index())) {
                add(LintCheck.UNUSED_TERMINAL, Severity.WARNING,
                        "Terminal " + s.displayName() + " is not used by any rule",
                        source == null ? null : source.terminal(s.name()), "never used");
            }
        }
    }

    private void unreachable() {
        for (Symbol s : g.symbols()) {
            if (s.isNonTerminal() && !f.reachable[s.index()]) {
                int p = firstProduction(s.index());
                add(LintCheck.UNREACHABLE, Severity.WARNING, "Non-terminal " + s.displayName()
                        + " cannot be reached from the start symbol " + name(g.startSymbolIndex()),
                        source == null || p < 0 ? null : source.head(p), "no rule leads here");
            }
        }
    }

    private void nonProductive() {
        for (Symbol s : g.symbols()) {
            if (s.isNonTerminal() && !f.productive(s.index())) {
                int p = firstProduction(s.index());
                boolean start = s.index() == g.startSymbolIndex();
                String message = start
                        ? "The start symbol " + s.displayName() + " derives no sentence, so the grammar accepts no input"
                        : "Non-terminal " + s.displayName() + " derives no sentence\n"
                                + "every rule of it needs a symbol that never ends in terminals (recursion without a "
                                + "base case?)";
                add(LintCheck.NON_PRODUCTIVE, start ? Severity.ERROR : Severity.WARNING, message,
                        source == null || p < 0 ? null : source.head(p), "derives no sentence");
            }
        }
    }

    /** {@code from} can start with {@code to}: production {@code prod}, body index {@code at}. */
    private record Edge(int from, int to, int prod, int at) {
        boolean hidden() {
            return at > 0;
        }
    }

    private void leftRecursion() {
        int n = g.symbols().size();
        List<List<Edge>> edges = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            edges.add(new ArrayList<>());
        }
        for (Production p : g.productions()) {
            for (int k = 0; k < p.body().size(); k++) {
                int s = p.body().get(k);
                if (!g.symbol(s).isNonTerminal()) {
                    break;
                }
                edges.get(p.head()).add(new Edge(p.head(), s, p.index(), k));
                if (!f.nullable(s)) {
                    break;
                }
            }
        }
        edges.forEach(l -> l.sort(Comparator.comparing(Edge::hidden)));
        Set<Integer> covered = new HashSet<>();
        for (Symbol a : g.symbols()) {
            if (!a.isNonTerminal()) {
                continue;
            }
            List<Edge> cycle = shortestCycle(a.index(), edges, n);
            if (cycle == null || (cycle.size() > 1 && covered.contains(a.index()))) {
                continue;
            }
            boolean hidden = cycle.stream().anyMatch(Edge::hidden);
            if (cycle.size() > 1) {
                cycle.forEach(e -> covered.add(e.from()));
            }
            StringBuilder path = new StringBuilder(a.displayName());
            cycle.forEach(e -> path.append(" -> ").append(name(e.to())));
            String message;
            if (hidden) {
                Edge e = cycle.stream().filter(Edge::hidden).findFirst().orElseThrow();
                List<String> empty = g.production(e.prod()).body().subList(0, e.at()).stream().map(this::name).toList();
                message = a.displayName() + " is left-recursive, hidden behind something that can be empty\n"
                        + path + "\n" + String.join(", ", empty) + " can derive the empty string, so "
                        + name(e.from()) + " can start with " + name(e.to());
            } else if (cycle.size() == 1) {
                message = a.displayName() + " is directly left-recursive";
            } else {
                message = a.displayName() + " is indirectly left-recursive\n" + path;
            }
            List<Label> labels = new ArrayList<>();
            if (source != null) {
                for (int i = 0; i < cycle.size(); i++) {
                    Edge e = cycle.get(i);
                    SourceMap.Span span = source.symbol(e.prod(), e.at());
                    if (span != null) {
                        String text = name(e.from()) + " can start with " + (e.to() == e.from() ? "itself" : name(e.to()));
                        labels.add(i == 0 ? Label.primary(span.start(), span.end(), text)
                                : Label.secondary(span.start(), span.end(), text));
                    }
                }
            }
            add(LintCheck.LEFT_RECURSION, Severity.WARNING, message, labels);
        }
    }

    /** Breadth-first search for the shortest way from {@code a} back to itself, or {@code null}. */
    private static List<Edge> shortestCycle(int a, List<List<Edge>> edges, int n) {
        Edge[] via = new Edge[n];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        boolean[] seen = new boolean[n];
        queue.add(a);
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            for (Edge e : edges.get(cur)) {
                if (e.to() == a) {
                    List<Edge> path = new ArrayList<>();
                    path.add(e);
                    for (int x = cur; x != a; x = path.get(0).from()) {
                        path.add(0, via[x]);
                    }
                    return path;
                }
                if (!seen[e.to()]) {
                    seen[e.to()] = true;
                    via[e.to()] = e;
                    queue.add(e.to());
                }
            }
        }
        return null;
    }

    private void neverReduced() {
        boolean[] reduced = new boolean[g.productions().size()];
        for (LalrState st : g.lalrStates()) {
            for (LalrAction a : st.actions()) {
                if (a instanceof LalrAction.Reduce r) {
                    reduced[r.target()] = true;
                }
            }
        }
        for (Production p : g.productions()) {
            if (reduced[p.index()] || !f.reachable[p.head()] || !f.productive(p.head())
                    || p.body().stream().anyMatch(s -> !f.productive(s))) {
                continue;   // an unreachable or non-productive rule is reported as that
            }
            String message = "Rule " + f.show(p, -1) + " is never reduced";
            for (GrammarCompilationException.Problem c : conflicts) {
                Conflict k = c.conflict();
                if (k != null && k.reduces().stream().anyMatch(r -> r.target() == p.index())) {
                    message += "\nit loses the conflict on " + k.lookahead().displayName();
                    break;
                }
            }
            add(LintCheck.NEVER_REDUCED, Severity.WARNING, message, source == null ? null : source.rule(p.index()),
                    "never reduced");
        }
    }

    private void conflicts() {
        List<Conflict> list = conflicts.stream().map(GrammarCompilationException.Problem::conflict).toList();
        List<ConflictInput.Result> inputs = ConflictInput.explain(f, list);
        for (int i = 0; i < list.size(); i++) {
            Conflict c = list.get(i);
            ConflictInput.Result r = inputs.get(i);
            boolean sr = c.shift() != null;
            StringBuilder m = new StringBuilder(sr ? "Shift/reduce" : "Reduce/reduce")
                    .append(" conflict on ").append(c.lookahead().displayName());
            if (!r.input().isEmpty()) {
                m.append("\nshortest input: ").append(r.input());
            }
            if (r.note() != null) {
                m.append('\n').append(r.note());
            }
            if (sr) {
                m.append("\nshift ").append(c.lookahead().displayName());
                if (!r.shiftItems().isEmpty()) {
                    m.append(", continuing ").append(String.join("; ", r.shiftItems()));
                }
            }
            for (LalrAction.Reduce red : c.reduces()) {
                m.append("\nreduce ").append(f.show(g.production(red.target()), -1));
            }
            GrammarCompilationException.Problem p = conflicts.get(i);
            List<Label> labels = p.labels().stream()
                    .map(x -> new Label(x.start(), x.end(), x.text(), x.primary())).toList();
            add(LintCheck.CONFLICT, Severity.WARNING, m.toString(), labels);
        }
    }
}
