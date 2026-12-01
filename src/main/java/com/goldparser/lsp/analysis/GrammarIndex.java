package com.goldparser.lsp.analysis;

import com.goldparser.grammar.MetaScanner;
import com.goldparser.grammar.MetaToken;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Where the names of a grammar are defined and used, found from the grammar's tokens alone, so it works for
 * grammars that do not compile (and even for ones that do not parse).
 */
public final class GrammarIndex {
    private static final List<String> GROUP_SUFFIXES = List.of(" start", " end", " line");

    private final String text;
    private final List<MetaToken> tokens;
    private final List<MetaScanner.Comment> comments;
    private final List<Statement> statements;
    private final List<Occurrence> occurrences;
    private final List<Rule> rules;

    GrammarIndex(String text, List<MetaToken> tokens, List<MetaScanner.Comment> comments,
                 List<Statement> statements, List<Occurrence> occurrences, List<Rule> rules) {
        this.text = text;
        this.tokens = List.copyOf(tokens);
        this.comments = List.copyOf(comments);
        this.statements = List.copyOf(statements);
        this.occurrences = List.copyOf(occurrences);
        this.rules = List.copyOf(rules);
    }

    /** @return the index of a grammar text */
    public static GrammarIndex of(String text) {
        return GrammarIndexBuilder.build(text);
    }

    public String text() {
        return text;
    }

    /** @return the grammar's tokens as the meta-language scanner found them */
    public List<MetaToken> tokens() {
        return tokens;
    }

    public List<MetaScanner.Comment> comments() {
        return comments;
    }

    /** @return the definitions in source order */
    public List<Statement> statements() {
        return statements;
    }

    /** @return every written name, in source order */
    public List<Occurrence> occurrences() {
        return occurrences;
    }

    /** @return the rule definitions in source order */
    public List<Rule> rules() {
        return rules;
    }

    /** @return the tokens of a definition */
    public List<MetaToken> tokensOf(Statement s) {
        return tokens.subList(s.tokenFrom(), s.tokenTo());
    }

    /** @return the source text of a definition */
    public String sourceOf(Statement s) {
        return s.span().of(text);
    }

    /** @return the definition at {@code offset}: the one that starts last at or before it, or {@code null} */
    public Statement statementAt(int offset) {
        Statement found = null;
        for (Statement s : statements) {
            if (s.span().start() <= offset) {
                found = s;
            }
        }
        return found;
    }

    /** @return the name written at {@code offset} (a character of it, else one ending right there) */
    public Optional<Occurrence> occurrenceAt(int offset) {
        for (Occurrence o : occurrences) {
            if (o.token().covers(offset)) {
                return Optional.of(o);
            }
        }
        for (Occurrence o : occurrences) {
            if (o.token().end() == offset) {
                return Optional.of(o);
            }
        }
        return Optional.empty();
    }

    /** @return the definitions of a name, in source order */
    public List<Occurrence> declarations(NameKind kind, String key) {
        return related(kind, key).stream().flatMap(k -> occurrences.stream()
                .filter(o -> o.declaration() && o.kind() == kind && o.key().equals(k))).toList();
    }

    /** @return every definition of that kind, in source order */
    public List<Occurrence> declarations(NameKind kind) {
        return occurrences.stream().filter(o -> o.declaration() && o.kind() == kind).toList();
    }

    /** @return every definition and use of a name, in source order */
    public List<Occurrence> occurrencesOf(NameKind kind, String key) {
        Set<String> keys = related(kind, key);
        return occurrences.stream().filter(o -> o.kind() == kind && keys.contains(o.key())).toList();
    }

    /** @return the uses of a name (not its definitions) that are in rules, terminals or sets, in source order */
    public List<Occurrence> usesOf(NameKind kind, String key) {
        return occurrencesOf(kind, key).stream().filter(o -> !o.declaration()).toList();
    }

    /**
     * @return the keys a name stands for: itself, or for the name of a lexical group ({@code Comment}, defined by
     *         {@code Comment Start} and {@code Comment End}) the keys of those terminals
     */
    Set<String> related(NameKind kind, String key) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(key);
        if (kind == NameKind.TERMINAL && occurrences.stream()
                .noneMatch(o -> o.declaration() && o.kind() == kind && o.key().equals(key))) {
            for (String suffix : GROUP_SUFFIXES) {
                if (occurrences.stream().anyMatch(o -> o.declaration() && o.kind() == kind
                        && o.key().equals(key + suffix))) {
                    keys.add(key + suffix);
                }
            }
        }
        return keys;
    }

    /** @return whether the name is a lexical group's terminal such as {@code Comment Start} */
    public static boolean isGroupTerminal(String key) {
        return GROUP_SUFFIXES.stream().anyMatch(key::endsWith);
    }

    /** @return the name of the start symbol: the {@code "Start Symbol"} parameter, else the first rule's head */
    public Optional<String> startSymbol() {
        for (Statement s : statements) {
            if (s.kind() != StatementKind.PARAMETER) {
                continue;
            }
            List<MetaToken> toks = tokensOf(s);
            if (toks.get(0).text().strip().equalsIgnoreCase("start symbol")) {
                return toks.stream().skip(2).filter(t -> !t.isOp("|")).map(t -> t.text().strip())
                        .filter(n -> !n.isEmpty()).findFirst();
            }
        }
        return rules.isEmpty() ? Optional.empty() : Optional.of(rules.get(0).head());
    }

    /** @return the rules that define a nonterminal */
    public List<Rule> rulesOf(String key) {
        return rules.stream().filter(r -> NameKey.of(r.head()).equals(key)).toList();
    }

    /** @return all names of a kind, once each, as first written in a definition */
    public List<String> namesOf(NameKind kind) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (Occurrence o : declarations(kind)) {
            if (seen.add(o.key())) {
                out.add(o.name());
            }
        }
        return out;
    }
}
