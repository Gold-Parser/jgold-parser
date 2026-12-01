package com.goldparser.lsp.analysis;

import com.goldparser.grammar.MetaScanner;
import com.goldparser.grammar.MetaToken;
import com.goldparser.grammar.MetaToken.Kind;
import com.goldparser.grammar.StatementBoundaries;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads the definitions of a grammar from its tokens and records every name in them. */
final class GrammarIndexBuilder {
    /** An occurrence before the final key of terminals is known. */
    private record Raw(NameKind kind, String name, TextSpan token, TextSpan nameSpan, boolean declaration,
                       boolean literal, int statement) { }

    private final String text;
    private final List<MetaToken> toks;
    private final List<Statement> statements = new ArrayList<>();
    private final List<Raw> raws = new ArrayList<>();
    private final List<Rule> rules = new ArrayList<>();

    private GrammarIndexBuilder(String text, List<MetaToken> toks) {
        this.text = text;
        this.toks = toks;
    }

    static GrammarIndex build(String text) {
        MetaScanner.Result scanned = MetaScanner.scan(text);
        GrammarIndexBuilder b = new GrammarIndexBuilder(text, scanned.tokens());
        for (StatementBoundaries.Range r : StatementBoundaries.split(scanned.tokens())) {
            b.statement(r);
        }
        return new GrammarIndex(text, scanned.tokens(), scanned.comments(), b.statements, b.occurrences(),
                b.rules);
    }

    // ----- definitions ---------------------------------------------------------------------------------------

    private void statement(StatementBoundaries.Range r) {
        MetaToken first = toks.get(r.from());
        MetaToken next = r.from() + 1 < r.to() ? toks.get(r.from() + 1) : null;
        StatementKind kind = StatementKind.UNKNOWN;
        int index = statements.size();
        int bodyFrom = r.from() + 2;
        if (first.kind() == Kind.QUOTED && next != null && next.isOp("=")) {
            kind = StatementKind.PARAMETER;
        } else if (first.kind() == Kind.SETREF && next != null && next.isOp("=")) {
            kind = StatementKind.SET;
        } else if (first.kind() == Kind.NONTERM && next != null && next.isOp("::=")) {
            kind = StatementKind.RULE;
        } else if (first.kind() == Kind.IDENT) {
            int k = r.from();
            while (k < r.to() && toks.get(k).kind() == Kind.IDENT) {
                k++;
            }
            if (k < r.to() && (toks.get(k).isOp("=") || toks.get(k).isOp("@="))) {
                kind = toks.get(k).isOp("=") ? StatementKind.TERMINAL : StatementKind.ATTRIBUTE;
                bodyFrom = k + 1;
                nameOf(index, kind, r.from(), k);
            }
        }
        statements.add(new Statement(kind, r.from(), r.to(), new TextSpan(first.start().offset(),
                toks.get(r.to() - 1).end().offset())));
        switch (kind) {
            case PARAMETER -> parameter(index, r);
            case SET -> set(index, r, bodyFrom);
            case RULE -> rule(index, r);
            case TERMINAL -> setUses(index, bodyFrom, r.to());
            default -> { }
        }
    }

    /** The name made of the identifiers {@code from..to} of a terminal definition or attribute. */
    private void nameOf(int statement, StatementKind kind, int from, int to) {
        StringBuilder name = new StringBuilder();
        for (int k = from; k < to; k++) {
            name.append(k > from ? " " : "").append(toks.get(k).text());
        }
        TextSpan span = new TextSpan(toks.get(from).start().offset(), toks.get(to - 1).end().offset());
        raws.add(new Raw(NameKind.TERMINAL, name.toString(), span, span, kind == StatementKind.TERMINAL, false,
                statement));
    }

    private void parameter(int statement, StatementBoundaries.Range r) {
        MetaToken head = toks.get(r.from());
        raws.add(new Raw(NameKind.PARAMETER, head.text().strip(), span(head), inner(head), true, false, statement));
        String key = NameKey.of(head.text());
        for (int k = r.from() + 2; k < r.to(); k++) {
            MetaToken t = toks.get(k);
            boolean name = t.kind() == Kind.NONTERM || t.kind() == Kind.IDENT || t.kind() == Kind.STRING;
            if (name && !t.text().isBlank()) {
                if (key.equals("start symbol")) {
                    raws.add(new Raw(NameKind.NONTERMINAL, t.text().strip(), span(t), inner(t), false, false,
                            statement));
                } else if (key.equals("virtual terminals")) {
                    raws.add(new Raw(NameKind.TERMINAL, t.text().strip(), span(t), inner(t), false, false,
                            statement));
                }
            }
        }
    }

    private void set(int statement, StatementBoundaries.Range r, int bodyFrom) {
        MetaToken head = toks.get(r.from());
        raws.add(new Raw(NameKind.SET, head.text().strip(), span(head), inner(head), true, false, statement));
        setUses(statement, bodyFrom, r.to());
    }

    private void setUses(int statement, int from, int to) {
        for (int k = from; k < to; k++) {
            MetaToken t = toks.get(k);
            if (t.kind() == Kind.SETREF && isSetName(t.text())) {
                raws.add(new Raw(NameKind.SET, t.text().strip(), span(t), inner(t), false, false, statement));
            }
        }
    }

    /** @return whether the text inside {@code {}} names a set rather than listing character codes */
    static boolean isSetName(String inner) {
        String s = inner.strip();
        return !s.isEmpty() && s.charAt(0) != '#' && s.charAt(0) != '&';
    }

    private void rule(int statement, StatementBoundaries.Range r) {
        MetaToken head = toks.get(r.from());
        if (!head.text().isBlank()) {
            raws.add(new Raw(NameKind.NONTERMINAL, head.text().strip(), span(head), inner(head), true, false,
                    statement));
        }
        List<List<RuleSymbol>> alternatives = new ArrayList<>();
        List<RuleSymbol> current = new ArrayList<>();
        for (int k = r.from() + 2; k < r.to(); k++) {
            MetaToken t = toks.get(k);
            switch (t.kind()) {
                case OP -> {
                    if (t.isOp("|")) {
                        alternatives.add(current);
                        current = new ArrayList<>();
                    }
                }
                case NONTERM -> {
                    if (!t.text().isBlank()) {
                        raws.add(new Raw(NameKind.NONTERMINAL, t.text().strip(), span(t), inner(t), false, false,
                                statement));
                        current.add(new RuleSymbol(true, t.text().strip(), false));
                    }
                }
                case IDENT, STRING -> {
                    boolean literal = t.kind() == Kind.STRING;
                    raws.add(new Raw(NameKind.TERMINAL, t.text(), span(t), literal ? inner(t) : span(t), false,
                            literal, statement));
                    current.add(new RuleSymbol(false, t.text(), literal));
                }
                default -> { }
            }
        }
        alternatives.add(current);
        if (!head.text().isBlank()) {
            rules.add(new Rule(statement, head.text().strip(), alternatives));
        }
    }

    // ----- spans ---------------------------------------------------------------------------------------------

    private static TextSpan span(MetaToken t) {
        return new TextSpan(t.start().offset(), t.end().offset());
    }

    /** The text between the brackets or quotes of a token, without white space around it. */
    private TextSpan inner(MetaToken t) {
        int start = t.start().offset();
        int end = t.end().offset();
        if (end - start < 2) {
            return new TextSpan(start, end);
        }
        int from = start + 1;
        int to = end - 1;
        while (from < to && Character.isWhitespace(text.charAt(from))) {
            from++;
        }
        while (to > from && Character.isWhitespace(text.charAt(to - 1))) {
            to--;
        }
        return new TextSpan(from, to);
    }

    // ----- keys ----------------------------------------------------------------------------------------------

    private List<Occurrence> occurrences() {
        Set<String> declared = new HashSet<>();
        for (Raw r : raws) {
            if (r.kind() == NameKind.TERMINAL && r.declaration()) {
                declared.add(NameKey.of(r.name()));
            }
        }
        List<Occurrence> out = new ArrayList<>();
        for (Raw r : raws) {
            String key = NameKey.of(r.name());
            if (r.kind() == NameKind.TERMINAL && !r.declaration() && !resolves(declared, key)) {
                key = NameKey.literal(r.name());
            }
            out.add(new Occurrence(r.kind(), r.name(), key, r.token(), r.nameSpan(), r.declaration(), r.literal(),
                    r.statement()));
        }
        out.sort(java.util.Comparator.comparingInt(o -> o.token().start()));
        return out;
    }

    /** A terminal name resolves when it is declared, or is the name of a lexical group that is. */
    private static boolean resolves(Set<String> declared, String key) {
        return declared.contains(key) || declared.contains(key + " start") || declared.contains(key + " end")
                || declared.contains(key + " line");
    }
}
