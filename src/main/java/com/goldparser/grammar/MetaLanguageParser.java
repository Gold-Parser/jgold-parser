package com.goldparser.grammar;

import com.goldparser.grammar.MetaToken.Kind;
import com.goldparser.model.AdvanceMode;
import com.goldparser.model.CharSet;
import com.goldparser.model.EndingMode;
import com.goldparser.model.SymbolKind;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads GOLD meta-language source ({@code .grm}) and produces a {@link GrammarDefinition} through a
 * {@link GrammarBuilder}. It understands properties, character sets, terminals (regular expressions),
 * lexical groups ({@code X Start / X End / X Line}), attributes ({@code @=}) and BNF rules.
 *
 * <p>Instances are single-use per call to {@link #parse(CharSequence)} but may be reused sequentially.
 */
public final class MetaLanguageParser {

    private record Attribute(String target, Map<String, String> values, MetaToken at) { }

    private static final class GroupParts {
        String prefix;
        RegexNode start;
        RegexNode end;
        RegexNode line;
        MetaToken startTok;
        MetaToken endTok;
    }

    private List<MetaToken> toks;
    private GrammarBuilder builder;
    private final List<Attribute> attributes = new ArrayList<>();
    private final Map<String, GroupParts> groupParts = new LinkedHashMap<>();
    private final List<GrammarSyntaxException.Problem> problems = new ArrayList<>();
    private final List<GrammarSyntaxException.Problem> warnings = new ArrayList<>();
    private CharSequence src = "";
    private int rpos;
    private int rend;
    private boolean goldConventions;

    /**
     * Makes the implicit {@code Whitespace} and {@code NewLine} terminals the ones GOLD Parser Builder writes
     * (see {@link GrammarBuilder#goldConventions(boolean)}).
     *
     * @param v {@code true} for GOLD's conventions
     * @return this parser
     */
    public MetaLanguageParser goldConventions(boolean v) {
        this.goldConventions = v;
        return this;
    }

    /**
     * Parses a grammar file (UTF-8).
     *
     * @param file path to a {@code .grm} file
     * @return the grammar definition
     */
    public GrammarDefinition parse(Path file) {
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Parses grammar source text.
     *
     * @param source GOLD meta-language text
     * @return the grammar definition
     * @throws GrammarSyntaxException on any syntax or consistency error
     */
    public GrammarDefinition parse(CharSequence source) {
        src = source;
        MetaScanner.Result scanned = MetaScanner.scan(source);
        toks = scanned.tokens();
        problems.clear();
        warnings.clear();
        problems.addAll(scanned.problems());
        builder = GrammarBuilder.create().goldConventions(goldConventions);
        attributes.clear();
        groupParts.clear();
        int pos = 0;
        while (pos < toks.size()) {
            int end = statementEnd(pos);
            try {
                statement(pos, end);
            } catch (GrammarSyntaxException e) {
                addProblems(e.problems());
            } catch (IllegalArgumentException e) {
                addProblems(List.of(new GrammarSyntaxException.Problem(e.getMessage(), toks.get(pos).start(),
                        toks.get(pos).end())));
            }
            pos = end;
        }
        if (problems.isEmpty()) {   // later checks would only repeat the fallout of the errors above
            try {
                finishGroups();
            } catch (IllegalArgumentException e) {
                problems.add(new GrammarSyntaxException.Problem(e.getMessage(), null, null));
            }
            for (Attribute a : attributes) {
                applyAttribute(a);
            }
        }
        if (!problems.isEmpty()) {
            throw new GrammarSyntaxException(problems.stream()
                    .sorted(java.util.Comparator.comparingInt(GrammarSyntaxException.Problem::line)).toList());
        }
        try {
            return builder.build();
        } catch (IllegalArgumentException e) {
            throw new GrammarSyntaxException(List.of(new GrammarSyntaxException.Problem(e.getMessage(), null, null)));
        }
    }

    /** @return the warnings of the last {@link #parse} (e.g. unrecognised parameters), in source order */
    public List<GrammarSyntaxException.Problem> warnings() {
        return List.copyOf(warnings);
    }

    /** Adds problems, except those on a line where the scanner already complained (they would be fallout). */
    private void addProblems(List<GrammarSyntaxException.Problem> found) {
        for (GrammarSyntaxException.Problem p : found) {
            boolean fallout = problems.stream().anyMatch(q -> q.line() == p.line() && p.line() > 0);
            if (!fallout) {
                problems.add(p);
            }
        }
    }

    // ----- statement boundaries -----------------------------------------------------------------------

    private int statementEnd(int from) {
        int j = from + 1;
        while (j < toks.size() && !isStatementStart(j)) {
            j++;
        }
        return j;
    }

    private boolean isStatementStart(int j) {
        MetaToken t = toks.get(j);
        if (!t.firstOnLine()) {
            return false;
        }
        MetaToken next = j + 1 < toks.size() ? toks.get(j + 1) : null;
        return switch (t.kind()) {
            case QUOTED, SETREF -> next != null && next.isOp("=");
            case NONTERM -> next != null && next.isOp("::=");
            case IDENT -> {
                int k = j;
                while (k < toks.size() && toks.get(k).kind() == Kind.IDENT && toks.get(k).line() == t.line()) {
                    k++;
                }
                yield k < toks.size() && toks.get(k).line() == t.line()
                        && (toks.get(k).isOp("=") || toks.get(k).isOp("@="));
            }
            default -> false;
        };
    }

    private GrammarSyntaxException err(MetaToken t, String msg) {
        return new GrammarSyntaxException(msg, t.start(), t.end());
    }

    /**
     * A "missing token" problem: {@code expected} was needed where token {@code at} stands (the first token of the
     * next definition, or past the end of the file, when the definition ended too early).
     */
    private GrammarSyntaxException expected(int at, String... expected) {
        MetaToken found = at < toks.size() ? toks.get(at) : null;
        MetaToken previous = at > 0 ? toks.get(at - 1) : null;
        List<String> names = List.of(expected);
        String wanted = names.stream().map(n -> "`" + n + "`").collect(java.util.stream.Collectors.joining(" or "));
        String got = found == null ? "end of file"
                : "`" + src.subSequence(found.start().offset(), found.end().offset()) + "`";
        com.goldparser.engine.Position from = found != null ? found.start() : previous.end();
        com.goldparser.engine.Position to = found != null ? found.end() : previous.end();
        com.goldparser.engine.Position insert = previous != null
                && (found == null || found.start().line() > previous.end().line()) ? previous.end() : null;
        return new GrammarSyntaxException(List.of(new GrammarSyntaxException.Problem(
                "expected " + wanted + ", found " + got, from, to, names, insert)));
    }

    private void statement(int s, int e) {
        MetaToken t = toks.get(s);
        MetaToken next = s + 1 < e ? toks.get(s + 1) : null;
        switch (t.kind()) {
            case QUOTED -> {
                if (next == null || !next.isOp("=")) {
                    throw expected(s + 1, "=");
                }
                property(s, e);
            }
            case SETREF -> {
                if (next == null || !next.isOp("=")) {
                    throw expected(s + 1, "=");
                }
                setDefinition(s, e);
            }
            case NONTERM -> {
                if (next == null || !next.isOp("::=")) {
                    throw expected(s + 1, "::=");
                }
                rule(s, e);
            }
            case IDENT -> {
                int k = s;
                while (k < e && toks.get(k).kind() == Kind.IDENT) {
                    k++;
                }
                if (k >= e) {
                    throw expected(k, "=", "@=");
                }
                String name = joinNames(s, k);
                if (toks.get(k).isOp("=")) {
                    terminal(name, k + 1, e, t, toks.get(k - 1));
                } else if (toks.get(k).isOp("@=")) {
                    attribute(name, k + 1, e, t);
                } else {
                    throw expected(k, "=", "@=");
                }
            }
            default -> throw err(t, "Unexpected '" + t.text() + "' at start of definition");
        }
    }

    private String joinNames(int from, int to) {
        StringBuilder sb = new StringBuilder();
        for (int k = from; k < to; k++) {
            if (k > from) {
                sb.append(' ');
            }
            sb.append(toks.get(k).text());
        }
        return sb.toString();
    }

    // ----- properties -----------------------------------------------------------------------------------

    private void property(int s, int e) {
        MetaToken keyTok = toks.get(s);
        String key = keyTok.text().trim().toLowerCase(Locale.ROOT);
        List<StringBuilder> segments = new ArrayList<>();
        segments.add(new StringBuilder());
        for (int k = s + 2; k < e; k++) {
            MetaToken t = toks.get(k);
            if (t.isOp("|")) {
                segments.add(new StringBuilder());
            } else {
                StringBuilder cur = segments.get(segments.size() - 1);
                if (cur.length() > 0) {
                    cur.append(' ');
                }
                cur.append(t.text());
            }
        }
        List<String> parts = new ArrayList<>();
        segments.forEach(sb -> parts.add(sb.toString()));
        String value = String.join("\n", parts);
        switch (key) {
            case "name" -> builder.name(value);
            case "version" -> builder.version(value);
            case "author" -> builder.author(value);
            case "about" -> builder.about(value);
            case "case sensitive" -> builder.caseSensitive(bool(value, keyTok));
            case "auto whitespace" -> builder.autoWhitespace(bool(value, keyTok));
            case "start symbol" -> builder.startSymbol(value.trim());
            case "virtual terminals" -> {
                for (String n : value.split("\\s+")) {
                    if (!n.isEmpty()) {
                        builder.virtualTerminal(n);
                    }
                }
            }
            case "character set", "character mapping", "generated by", "generated date" -> {
                /* known GOLD parameters without compile-time meaning here */
            }
            default -> warnings.add(new GrammarSyntaxException.Problem(
                    "Unrecognized parameter: '" + keyTok.text() + "'", keyTok.start(), keyTok.end()));
        }
    }

    private boolean bool(String v, MetaToken at) {
        return switch (v.trim().toLowerCase(Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw err(at, "Expected True or False but found '" + v + "'");
        };
    }

    // ----- character sets ---------------------------------------------------------------------------------

    private void setDefinition(int s, int e) {
        MetaToken nameTok = toks.get(s);
        builder.charSet(nameTok.text(), setExpression(s + 2, e, nameTok));
    }

    private CharSet setExpression(int s, int e, MetaToken at) {
        if (s >= e) {
            throw err(at, "Empty set definition");
        }
        CharSet result = setTerm(toks.get(s));
        int k = s + 1;
        while (k < e) {
            MetaToken op = toks.get(k);
            if (k + 1 >= e || !(op.isOp("+") || op.isOp("-"))) {
                throw err(op, "Expected '+' or '-' followed by a set");
            }
            CharSet rhs = setTerm(toks.get(k + 1));
            result = op.isOp("+") ? result.union(rhs) : result.minus(rhs);
            k += 2;
        }
        return result;
    }

    private CharSet setTerm(MetaToken t) {
        return switch (t.kind()) {
            case SETREF -> resolveSet(t);
            case SETLIT -> literalSet(t.text());
            default -> throw err(t, "Expected a set but found '" + t.text() + "'");
        };
    }

    private CharSet literalSet(String chars) {
        return CharSet.of(chars);
    }

    private CharSet resolveSet(MetaToken t) {
        String text = t.text().trim();
        if (text.startsWith("#") || text.startsWith("&")) {
            try {
                CharSet result = CharSet.empty();
                for (String item : text.split(",")) {
                    int dots = item.indexOf("..");
                    result = result.union(dots < 0 ? CharSet.ofChar(code(item))
                            : CharSet.range(code(item.substring(0, dots)), code(item.substring(dots + 2))));
                }
                return result;
            } catch (IllegalArgumentException ex) {
                throw err(t, "Invalid character code in {" + text + "}: " + ex.getMessage());
            }
        }
        return builder.findCharSet(text).orElseThrow(() -> err(t, "Undefined set {" + text + "}"));
    }

    private static int code(String s) {
        s = s.trim();
        if (s.startsWith("#")) {
            return Integer.parseInt(s.substring(1).trim());
        }
        if (s.startsWith("&")) {
            return Integer.parseInt(s.substring(1).trim(), 16);
        }
        throw new IllegalArgumentException("expected #n or &hex");
    }

    // ----- terminals -----------------------------------------------------------------------------------------

    private void terminal(String name, int s, int e, MetaToken at, MetaToken lastNameToken) {
        RegexNode regex = regex(s, e, at);
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(" start")) {
            GroupParts p = parts(name.substring(0, name.length() - 6));
            p.start = regex;
            p.startTok = at;
        } else if (lower.endsWith(" end")) {
            GroupParts p = parts(name.substring(0, name.length() - 4));
            p.end = regex;
            p.endTok = at;
        } else if (lower.endsWith(" line")) {
            GroupParts p = parts(name.substring(0, name.length() - 5));
            p.line = regex;
        } else {
            builder.terminal(name, regex).terminalAt(name, at.start(), lastNameToken.end());
        }
    }

    private GroupParts parts(String prefix) {
        return groupParts.computeIfAbsent(prefix.toLowerCase(Locale.ROOT), k -> {
            GroupParts p = new GroupParts();
            p.prefix = prefix;
            return p;
        });
    }

    private void finishGroups() {
        for (GroupParts p : groupParts.values()) {
            if (p.start != null && p.end != null) {
                builder.blockGroup(p.prefix, p.start, p.end);
            } else if (p.start != null) {
                problems.add(new GrammarSyntaxException.Problem("'" + p.prefix + " Start' is defined without '"
                        + p.prefix + " End'", p.startTok.start(), p.startTok.end()));
            } else if (p.end != null) {
                problems.add(new GrammarSyntaxException.Problem("'" + p.prefix + " End' is defined without '"
                        + p.prefix + " Start'", p.endTok.start(), p.endTok.end()));
            }
            if (p.line != null) {
                builder.lineGroup(p.prefix, p.line);
            }
        }
    }

    // ----- regular expressions ---------------------------------------------------------------------------------

    private RegexNode regex(int s, int e, MetaToken at) {
        if (s >= e) {
            throw err(at, "Empty terminal definition");
        }
        rpos = s;
        rend = e;
        RegexNode n = regexAlternation();
        if (rpos < rend) {
            throw err(toks.get(rpos), "Unexpected '" + toks.get(rpos).text() + "' in terminal definition");
        }
        return n;
    }

    private RegexNode regexAlternation() {
        List<RegexNode> options = new ArrayList<>();
        options.add(regexSequence());
        while (rpos < rend && toks.get(rpos).isOp("|")) {
            rpos++;
            options.add(regexSequence());
        }
        return options.size() == 1 ? options.get(0) : new RegexNode.Alternation(options);
    }

    private RegexNode regexSequence() {
        List<RegexNode> parts = new ArrayList<>();
        while (rpos < rend && !toks.get(rpos).isOp("|") && !toks.get(rpos).isOp(")")) {
            parts.add(regexPostfix());
        }
        if (parts.isEmpty()) {
            throw err(toks.get(Math.min(rpos, toks.size() - 1)), "Empty expression in terminal definition");
        }
        return parts.size() == 1 ? parts.get(0) : new RegexNode.Sequence(parts);
    }

    private RegexNode regexPostfix() {
        RegexNode atom = regexAtom();
        while (rpos < rend) {
            MetaToken t = toks.get(rpos);
            if (t.isOp("*")) {
                atom = new RegexNode.ZeroOrMore(atom);
            } else if (t.isOp("+")) {
                atom = new RegexNode.OneOrMore(atom);
            } else if (t.isOp("?")) {
                atom = new RegexNode.ZeroOrOne(atom);
            } else {
                break;
            }
            rpos++;
        }
        return atom;
    }

    private RegexNode regexAtom() {
        MetaToken t = toks.get(rpos++);
        return switch (t.kind()) {
            case STRING, IDENT -> new RegexNode.Literal(t.text());
            case SETREF -> new RegexNode.Chars(resolveSet(t));
            case SETLIT -> new RegexNode.Chars(literalSet(t.text()));
            case OP -> {
                if (t.isOp("(")) {
                    RegexNode inner = regexAlternation();
                    if (rpos >= rend || !toks.get(rpos).isOp(")")) {
                        throw expected(rpos, ")");
                    }
                    rpos++;
                    yield inner;
                }
                if (t.isOp("-") || t.isOp("=")) {
                    yield new RegexNode.Literal(t.text());
                }
                throw err(t, "Unexpected '" + t.text() + "' in terminal definition");
            }
            default -> throw err(t, "Unexpected '" + t.text() + "' in terminal definition");
        };
    }

    // ----- rules ------------------------------------------------------------------------------------------------

    private void rule(int s, int e) {
        GrammarBuilder.RuleBuilder rb = builder.rule(toks.get(s).text()).at(toks.get(s).start(), toks.get(s).end());
        List<SymbolRef> current = new ArrayList<>();
        for (int k = s + 2; k < e; k++) {
            MetaToken t = toks.get(k);
            switch (t.kind()) {
                case OP -> {
                    if (!t.isOp("|")) {
                        throw err(t, "Unexpected '" + t.text() + "' in rule");
                    }
                    rb.alt(current);
                    current = new ArrayList<>();
                }
                case NONTERM -> {
                    if (!t.text().isEmpty()) {
                        current.add(SymbolRef.nonTerminal(t.text(), t.start(), t.end()));
                    }
                }
                case STRING, IDENT -> current.add(SymbolRef.terminal(t.text(), t.start(), t.end()));
                default -> throw err(t, "Unexpected '" + t.text() + "' in rule");
            }
        }
        rb.alt(current);
    }

    // ----- attributes -----------------------------------------------------------------------------------------------

    private void attribute(String name, int s, int e, MetaToken at) {
        if (s >= e || toks.get(s).kind() != Kind.SETREF) {
            throw err(at, "Expected { ... } after '@='");
        }
        attributes.add(new Attribute(name, parseAttributeList(toks.get(s).text(), toks.get(s)), at));
    }

    private Map<String, String> parseAttributeList(String raw, MetaToken at) {
        Map<String, String> out = new LinkedHashMap<>();
        int depth = 0;
        int start = 0;
        List<String> items = new ArrayList<>();
        for (int k = 0; k <= raw.length(); k++) {
            char c = k < raw.length() ? raw.charAt(k) : ',';
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            } else if (c == ',' && depth == 0) {
                items.add(raw.substring(start, k));
                start = k + 1;
            }
        }
        for (String item : items) {
            if (item.isBlank()) {
                continue;
            }
            int eq = item.indexOf('=');
            if (eq < 0) {
                throw err(at, "Expected 'name = value' in attribute list but found '" + item.trim() + "'");
            }
            out.put(item.substring(0, eq).trim().toLowerCase(Locale.ROOT), item.substring(eq + 1).trim());
        }
        return out;
    }

    private void applyAttribute(Attribute a) {
        try {
            if (builder.hasGroup(a.target())) {
                applyGroupAttributes(a);
            } else {
                for (Map.Entry<String, String> en : a.values().entrySet()) {
                    String v = en.getValue().toLowerCase(Locale.ROOT);
                    switch (en.getKey()) {
                        case "type" -> builder.terminalKind(a.target(), switch (v) {
                            case "noise" -> SymbolKind.NOISE;
                            case "content" -> SymbolKind.TERMINAL;
                            default -> throw new IllegalArgumentException("Type must be Content or Noise, not " + v);
                        });
                        case "source" -> builder.terminalSource(a.target(), switch (v) {
                            case "virtual" -> true;
                            case "lexer" -> false;
                            default -> throw new IllegalArgumentException("Source must be Lexer or Virtual, not " + v);
                        });
                        default -> throw new IllegalArgumentException("Unknown terminal attribute '" + en.getKey() + "'");
                    }
                }
            }
        } catch (IllegalArgumentException ex) {
            problems.add(new GrammarSyntaxException.Problem(ex.getMessage(), a.at().start(), a.at().end()));
        }
    }

    private void applyGroupAttributes(Attribute a) {
        AdvanceMode advance = null;
        EndingMode ending = null;
        List<String> nesting = null;
        for (Map.Entry<String, String> en : a.values().entrySet()) {
            String raw = en.getValue();
            String v = raw.toLowerCase(Locale.ROOT);
            switch (en.getKey()) {
                case "advance" -> advance = switch (v) {
                    case "token" -> AdvanceMode.TOKEN;
                    case "character" -> AdvanceMode.CHARACTER;
                    default -> throw new IllegalArgumentException("Advance must be Token or Character, not " + v);
                };
                case "ending" -> ending = switch (v) {
                    case "open" -> EndingMode.OPEN;
                    case "closed" -> EndingMode.CLOSED;
                    default -> throw new IllegalArgumentException("Ending must be Open or Closed, not " + v);
                };
                case "nesting" -> {
                    if (v.equals("all")) {
                        nesting = List.of(GroupDef.ALL);
                    } else if (v.equals("none")) {
                        nesting = List.of();
                    } else if (v.equals("self")) {
                        nesting = List.of(a.target());
                    } else {
                        String inner = raw.startsWith("{") && raw.endsWith("}") ? raw.substring(1, raw.length() - 1) : raw;
                        nesting = new ArrayList<>();
                        for (String n : inner.split(",")) {
                            if (!n.isBlank()) {
                                nesting.add(n.trim());
                            }
                        }
                    }
                }
                default -> throw new IllegalArgumentException("Unknown group attribute '" + en.getKey() + "'");
            }
        }
        builder.groupAttributes(a.target(), advance, ending, nesting);
    }
}
