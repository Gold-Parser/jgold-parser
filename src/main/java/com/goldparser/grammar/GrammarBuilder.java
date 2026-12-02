package com.goldparser.grammar;

import com.goldparser.engine.Position;
import com.goldparser.model.AdvanceMode;
import com.goldparser.model.CharSet;
import com.goldparser.model.EndingMode;
import com.goldparser.model.GrammarProperties;
import com.goldparser.model.SymbolKind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Fluent builder (Builder pattern) for {@link GrammarDefinition}. It also implements the GOLD conventions
 * that are not visible in the BNF itself: lexical groups derived from {@code X Start / X End / X Line},
 * the implicit {@code Whitespace} and {@code NewLine} terminals, and the default noise classification.
 *
 * <pre>{@code
 * GrammarDefinition def = GrammarBuilder.grammar("Calc")
 *     .startSymbol("Expr")
 *     .terminal("Number", RegexNode.plus(RegexNode.set(PredefinedCharSets.find("Digit").get())))
 *     .rule("Expr")
 *         .alt("<Expr>", "'+'", "<Term>")
 *         .alt("<Term>")
 *         .done()
 *     .build();
 * }</pre>
 */
public final class GrammarBuilder {

    private static final class TermSpec {
        final String name;
        RegexNode regex;
        SymbolKind kind;
        boolean virtual;

        TermSpec(String name, RegexNode regex, SymbolKind kind, boolean virtual) {
            this.name = name;
            this.regex = regex;
            this.kind = kind;
            this.virtual = virtual;
        }
    }

    private static final class GroupSpec {
        final String name;
        final String container;
        final String start;
        final String end;
        final boolean line;
        AdvanceMode advance = AdvanceMode.CHARACTER;
        EndingMode ending;
        List<String> nesting = List.of();

        GroupSpec(String name, String container, String start, String end, boolean line) {
            this.name = name;
            this.container = container;
            this.start = start;
            this.end = end;
            this.line = line;
            this.ending = line ? EndingMode.OPEN : EndingMode.CLOSED;
        }
    }

    private String name = "";
    private String version = "";
    private String author = "";
    private String about = "";
    private boolean caseSensitive = false;
    private boolean autoWhitespace = true;
    private boolean goldConventions;
    private String startSymbol;
    private final Map<String, CharSet> sets = new LinkedHashMap<>();
    private final Map<String, TermSpec> terminals = new LinkedHashMap<>();
    private final Map<String, com.goldparser.engine.Position[]> terminalSpans = new HashMap<>();
    private final Map<String, GroupSpec> groups = new LinkedHashMap<>();
    private final Map<String, SymbolKind> kindOverrides = new LinkedHashMap<>();
    private final Set<String> virtualOverrides = new HashSet<>();
    private final Map<String, String> virtualNames = new LinkedHashMap<>();
    private final List<ProductionDef> productions = new ArrayList<>();

    /** @return a new, empty builder */
    public static GrammarBuilder create() {
        return new GrammarBuilder();
    }

    /** @return a new builder with the grammar name already set */
    public static GrammarBuilder grammar(String name) {
        return new GrammarBuilder().name(name);
    }

    private static String key(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    // ----- properties -----------------------------------------------------------------------------

    public GrammarBuilder name(String v) { this.name = v; return this; }
    public GrammarBuilder version(String v) { this.version = v; return this; }
    public GrammarBuilder author(String v) { this.author = v; return this; }
    public GrammarBuilder about(String v) { this.about = v; return this; }
    /** Sets case sensitivity of the generated lexer (GOLD default: {@code false}). */
    public GrammarBuilder caseSensitive(boolean v) { this.caseSensitive = v; return this; }
    /** Enables/disables the implicit {@code Whitespace} terminal (GOLD default: enabled). */
    public GrammarBuilder autoWhitespace(boolean v) { this.autoWhitespace = v; return this; }
    /**
     * Makes the implicit terminals the ones GOLD Parser Builder writes: {@code Whitespace} over GOLD's full
     * Unicode white space, and a {@code NewLine} that lists the line feed, carriage return (optionally followed by a
     * line feed), line separator and paragraph separator as separate alternatives.
     */
    public GrammarBuilder goldConventions(boolean v) { this.goldConventions = v; return this; }
    /** Sets the start nonterminal (name without angle brackets). */
    public GrammarBuilder startSymbol(String v) { this.startSymbol = v; return this; }

    // ----- character sets ---------------------------------------------------------------------------

    /**
     * Registers a named character set usable by later definitions.
     *
     * @param setName name without braces
     * @param set     the characters
     * @return this builder
     */
    public GrammarBuilder charSet(String setName, CharSet set) {
        sets.put(key(setName), set);
        return this;
    }

    /**
     * Looks up a user-defined set, then a predefined one.
     *
     * @param setName name without braces, case-insensitive
     * @return the set, if known
     */
    public Optional<CharSet> findCharSet(String setName) {
        CharSet user = sets.get(key(setName.trim()));
        return user != null ? Optional.of(user) : PredefinedCharSets.find(setName);
    }

    // ----- terminals --------------------------------------------------------------------------------

    /**
     * Records where a terminal's name is written in the grammar source.
     *
     * @param terminalName terminal name
     * @param start        start of the name
     * @param end          end of the name (exclusive)
     * @return this builder
     */
    public GrammarBuilder terminalAt(String terminalName, com.goldparser.engine.Position start,
                                     com.goldparser.engine.Position end) {
        terminalSpans.put(terminalName, new com.goldparser.engine.Position[] {start, end});
        return this;
    }

    /** Declares a terminal (content unless the name implies noise, e.g. {@code Whitespace}). */
    public GrammarBuilder terminal(String terminalName, RegexNode regex) {
        terminals.put(terminalName, new TermSpec(terminalName, regex, null, false));
        return this;
    }

    /** Declares a noise terminal: recognised by the lexer, invisible to the parser. */
    public GrammarBuilder noiseTerminal(String terminalName, RegexNode regex) {
        terminals.put(terminalName, new TermSpec(terminalName, regex, SymbolKind.NOISE, false));
        return this;
    }

    /** Declares a virtual terminal: in the symbol table but never produced by the DFA. */
    public GrammarBuilder virtualTerminal(String terminalName) {
        TermSpec existing = findTerminal(terminalName);
        if (existing != null) {
            existing.virtual = true;
        } else {
            terminals.put(terminalName, new TermSpec(terminalName, null, null, true));
        }
        return this;
    }

    private TermSpec findTerminal(String terminalName) {
        TermSpec exact = terminals.get(terminalName);
        if (exact != null) {
            return exact;
        }
        return terminals.values().stream().filter(t -> t.name.equalsIgnoreCase(terminalName)).findFirst().orElse(null);
    }

    /** Terminal attribute {@code Type}: overrides the content/noise classification. */
    public GrammarBuilder terminalKind(String terminalName, SymbolKind kind) {
        if (kind != SymbolKind.TERMINAL && kind != SymbolKind.NOISE) {
            throw new IllegalArgumentException("Type must be Content or Noise");
        }
        kindOverrides.put(key(terminalName), kind);
        return this;
    }

    /** Terminal attribute {@code Source}: {@code true} makes the terminal virtual. */
    public GrammarBuilder terminalSource(String terminalName, boolean virtual) {
        if (virtual) {
            virtualNames.putIfAbsent(key(terminalName), terminalName);
            virtualOverrides.add(key(terminalName));
        } else {
            virtualOverrides.remove(key(terminalName));
        }
        return this;
    }

    // ----- lexical groups ---------------------------------------------------------------------------

    /**
     * Declares a block group ({@code prefix Start}, {@code prefix End}, container {@code prefix}).
     *
     * @param prefix group prefix such as "Comment"
     * @param start  pattern of the start symbol
     * @param end    pattern of the end symbol
     * @return this builder
     */
    public GrammarBuilder blockGroup(String prefix, RegexNode start, RegexNode end) {
        String startName = prefix + " Start";
        String endName = prefix + " End";
        terminals.put(startName, new TermSpec(startName, start, SymbolKind.GROUP_START, false));
        terminals.put(endName, new TermSpec(endName, end, SymbolKind.GROUP_END, false));
        terminals.putIfAbsent(prefix, new TermSpec(prefix, null, null, true));
        groups.put(prefix + " Block", new GroupSpec(prefix + " Block", prefix, startName, endName, false));
        return this;
    }

    /**
     * Declares a line group ({@code prefix Line}); it ends at the NewLine terminal, which is created
     * implicitly when absent.
     *
     * @param prefix group prefix such as "Comment"
     * @param start  pattern of the start symbol
     * @return this builder
     */
    public GrammarBuilder lineGroup(String prefix, RegexNode start) {
        String startName = prefix + " Line";
        terminals.put(startName, new TermSpec(startName, start, SymbolKind.GROUP_START, false));
        terminals.putIfAbsent(prefix, new TermSpec(prefix, null, null, true));
        groups.put(startName, new GroupSpec(startName, prefix, startName, null, true));
        return this;
    }

    /** @return {@code true} if a group with this name (case-insensitive) exists */
    public boolean hasGroup(String groupName) {
        return findGroup(groupName) != null;
    }

    private GroupSpec findGroup(String groupName) {
        return groups.values().stream().filter(g -> g.name.equalsIgnoreCase(groupName)).findFirst().orElse(null);
    }

    /**
     * Group attributes {@code Advance}, {@code Ending} and {@code Nesting}; {@code null} keeps the default.
     *
     * @throws IllegalArgumentException if the group does not exist
     */
    public GrammarBuilder groupAttributes(String groupName, AdvanceMode advance, EndingMode ending,
                                          List<String> nesting) {
        GroupSpec g = findGroup(groupName);
        if (g == null) {
            throw new IllegalArgumentException("Unknown group: " + groupName);
        }
        if (advance != null) {
            g.advance = advance;
        }
        if (ending != null) {
            g.ending = ending;
        }
        if (nesting != null) {
            g.nesting = List.copyOf(nesting);
        }
        return this;
    }

    // ----- rules ------------------------------------------------------------------------------------

    /**
     * Starts a rule; add alternatives with {@link RuleBuilder#alt(String...)} and finish with
     * {@link RuleBuilder#done()}.
     *
     * @param head head nonterminal name (without angle brackets)
     * @return the rule builder
     */
    public RuleBuilder rule(String head) {
        return new RuleBuilder(head);
    }

    /** Builder for the alternatives of one rule. */
    public final class RuleBuilder {
        private final String head;
        private Position headStart;
        private Position headEnd;

        private RuleBuilder(String head) {
            this.head = head;
        }

        /** Records where the head is written in the grammar source (for error reports). */
        public RuleBuilder at(Position start, Position end) {
            this.headStart = start;
            this.headEnd = end;
            return this;
        }

        /** Adds an alternative from symbol references. */
        public RuleBuilder alt(SymbolRef... body) {
            productions.add(new ProductionDef(head, List.of(body), headStart, headEnd));
            return this;
        }

        /** Adds an alternative from compact text ({@code <NT>}, {@code 'literal'}, or a terminal name). */
        public RuleBuilder alt(String... body) {
            List<SymbolRef> refs = new ArrayList<>();
            for (String s : body) {
                refs.add(SymbolRef.parse(s));
            }
            productions.add(new ProductionDef(head, refs, headStart, headEnd));
            return this;
        }

        /** Adds an alternative from a list of references. */
        public RuleBuilder alt(List<SymbolRef> body) {
            productions.add(new ProductionDef(head, body, headStart, headEnd));
            return this;
        }

        /** Adds the empty (nullable) alternative. */
        public RuleBuilder empty() {
            productions.add(new ProductionDef(head, List.of(), headStart, headEnd));
            return this;
        }

        /** @return the enclosing grammar builder */
        public GrammarBuilder done() {
            return GrammarBuilder.this;
        }

        /** Convenience: finishes the rule and builds the grammar. */
        public GrammarDefinition build() {
            return GrammarBuilder.this.build();
        }
    }

    /**
     * The kind a terminal gets when no {@code Type} attribute says otherwise.
     *
     * @param name          terminal name
     * @param groupContainer whether a lexical group has this terminal as its container
     * @param hasLineGroup  whether the grammar has a line group
     * @param referenced    whether a rule uses the terminal
     * @return NOISE for {@code Whitespace}, a {@code Comment} container and an unused {@code NewLine} of a grammar
     *         with a line group; TERMINAL otherwise
     */
    public static SymbolKind impliedKind(String name, boolean groupContainer, boolean hasLineGroup,
                                         boolean referenced) {
        String k = key(name);
        boolean noise = k.equals("whitespace") || k.equals("comment") && groupContainer
                || k.equals("newline") && hasLineGroup && !referenced;
        return noise ? SymbolKind.NOISE : SymbolKind.TERMINAL;
    }

    // ----- build ------------------------------------------------------------------------------------

    /**
     * Applies the GOLD conventions and produces the immutable definition.
     *
     * @return the grammar definition
     */
    public GrammarDefinition build() {
        Map<String, TermSpec> t = new LinkedHashMap<>(terminals);
        boolean hasLineGroup = groups.values().stream().anyMatch(g -> g.line);

        if (goldConventions) {
            // GOLD keeps a terminal whose Source is Virtual, declared by attribute alone, as a symbol that the
            // lexer never produces; without this it would become a literal keyword of the same name.
            for (Map.Entry<String, String> v : virtualNames.entrySet()) {
                if (virtualOverrides.contains(v.getKey()) && t.values().stream().noneMatch(s -> key(s.name).equals(v.getKey()))) {
                    t.put(v.getValue(), new TermSpec(v.getValue(), null, null, true));
                }
            }
        }
        TermSpec newline = t.values().stream().filter(s -> s.name.equalsIgnoreCase("NewLine")).findFirst().orElse(null);
        if (hasLineGroup && newline == null) {
            CharSet cr = CharSet.ofChar('\r');
            CharSet lf = CharSet.ofChar('\n');
            RegexNode regex = goldConventions
                    ? RegexNode.alt(RegexNode.set(lf), RegexNode.seq(RegexNode.set(cr), RegexNode.opt(RegexNode.set(lf))),
                            RegexNode.set(CharSet.ofChar(0x2028)), RegexNode.set(CharSet.ofChar(0x2029)))
                    : RegexNode.alt(RegexNode.seq(RegexNode.set(cr), RegexNode.set(lf)), RegexNode.set(cr),
                            RegexNode.set(lf));
            newline = new TermSpec("NewLine", regex, null, false);
            t.put("NewLine", newline);
        }
        TermSpec explicitWhitespace = t.values().stream().filter(s -> s.name.equalsIgnoreCase("Whitespace"))
                .findFirst().orElse(null);
        if (hasLineGroup && explicitWhitespace != null && explicitWhitespace.regex != null) {
            // A line group ends at the NewLine terminal, so a Whitespace the template author wrote, say
            // {Whitespace}+, must not also swallow line breaks: it would win the tie (and, followed by an indent,
            // the longest match) and the comment would never end. GOLD adjusts the definition the same way.
            t.put(explicitWhitespace.name, new TermSpec(explicitWhitespace.name,
                    explicitWhitespace.regex.without(newline.regex.alphabet()), explicitWhitespace.kind,
                    explicitWhitespace.virtual));
        }
        boolean hasWhitespace = explicitWhitespace != null;
        if (autoWhitespace && !hasWhitespace) {
            CharSet ws = PredefinedCharSets.find("Whitespace").orElseThrow();
            if (goldConventions) {
                // GOLD's implicit white space is {All Whitespace}, which it defines with a stray U+2026
                ws = PredefinedCharSets.find("All Whitespace").orElseThrow().union(CharSet.ofChar(0x2026));
                if (newline != null) {
                    ws = ws.minus(PredefinedCharSets.find("All Newline").orElseThrow());
                }
            } else if (newline != null) {
                ws = ws.minus(CharSet.of("\r\n"));
            }
            t.put("Whitespace", new TermSpec("Whitespace", RegexNode.plus(RegexNode.set(ws)), SymbolKind.NOISE, false));
        }

        Set<String> referenced = new HashSet<>();
        for (ProductionDef p : productions) {
            for (SymbolRef r : p.body()) {
                if (r instanceof SymbolRef.TerminalRef) {
                    referenced.add(key(r.name()));
                }
            }
        }
        Set<String> containers = new HashSet<>();
        groups.values().forEach(g -> containers.add(key(g.container)));

        List<TerminalDef> out = new ArrayList<>();
        for (TermSpec s : t.values()) {
            String k = key(s.name);
            SymbolKind kind = s.kind;
            boolean isGroupSymbol = kind == SymbolKind.GROUP_START || kind == SymbolKind.GROUP_END;
            if (!isGroupSymbol) {
                SymbolKind override = kindOverrides.get(k);
                if (override != null) {
                    kind = override;
                } else if (kind == null) {
                    kind = impliedKind(s.name, containers.contains(k), hasLineGroup, referenced.contains(k));
                }
            }
            boolean virtual = s.virtual || virtualOverrides.contains(k);
            com.goldparser.engine.Position[] span = terminalSpans.get(s.name);
            out.add(new TerminalDef(s.name, virtual ? null : s.regex, kind, virtual,
                    span == null ? null : span[0], span == null ? null : span[1]));
        }

        List<GroupDef> groupDefs = new ArrayList<>();
        for (GroupSpec g : groups.values()) {
            String end = g.line ? newline.name : g.end;
            groupDefs.add(new GroupDef(g.name, g.container, g.start, end, g.line, g.advance, g.ending, g.nesting));
        }

        return new GrammarDefinition(new GrammarProperties(name, version, author, about, caseSensitive),
                startSymbol, out, groupDefs, productions);
    }
}
