package com.goldparser.generator;

import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GroupDef;
import com.goldparser.grammar.ProductionDef;
import com.goldparser.grammar.RegexNode;
import com.goldparser.grammar.SymbolRef;
import com.goldparser.grammar.TerminalDef;
import com.goldparser.model.AdvanceMode;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.EndingMode;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Facade that turns a {@link GrammarDefinition} into an immutable {@link CompiledGrammar}: it resolves symbol
 * references, then delegates to a {@link DfaTableBuilder} and a {@link LalrTableBuilder}. It depends only on those
 * abstractions (Dependency Inversion) and on a pluggable {@link ConflictResolutionStrategy}.
 */
public final class GrammarCompiler {
    private final DfaTableBuilder dfaBuilder;
    private final LalrTableBuilder lalrBuilder;
    private final ConflictResolutionStrategy strategy;
    private final GenerationListener listener;
    private final boolean requireStartSymbol;

    /**
     * @param dfaBuilder  lexer table builder
     * @param lalrBuilder parser table builder
     * @param strategy    conflict policy
     * @param listener    observer of the compilation
     */
    public GrammarCompiler(DfaTableBuilder dfaBuilder, LalrTableBuilder lalrBuilder,
                           ConflictResolutionStrategy strategy, GenerationListener listener) {
        this(dfaBuilder, lalrBuilder, strategy, listener, false);
    }

    /**
     * @param dfaBuilder         lexer table builder
     * @param lalrBuilder        parser table builder
     * @param strategy           conflict policy
     * @param listener           observer of the compilation
     * @param requireStartSymbol {@code true}: a grammar without a "Start Symbol" property is an error; otherwise the
     *                           first rule's head is used, with a warning
     */
    public GrammarCompiler(DfaTableBuilder dfaBuilder, LalrTableBuilder lalrBuilder,
                           ConflictResolutionStrategy strategy, GenerationListener listener,
                           boolean requireStartSymbol) {
        this.requireStartSymbol = requireStartSymbol;
        this.dfaBuilder = Objects.requireNonNull(dfaBuilder);
        this.lalrBuilder = Objects.requireNonNull(lalrBuilder);
        this.strategy = Objects.requireNonNull(strategy);
        this.listener = Objects.requireNonNull(listener);
    }

    /** @return a compiler with the standard builders, strict conflicts and no listener */
    public static GrammarCompiler withDefaults() {
        return builder().build();
    }

    /** @return a fluent configurator */
    public static Builder builder() {
        return new Builder();
    }

    /** Fluent configuration of a {@link GrammarCompiler}. */
    public static final class Builder {
        private DfaTableBuilder dfa = new SubsetConstructionDfaBuilder();
        private LalrTableBuilder lalr = new LalrOneTableBuilder();
        private ConflictResolutionStrategy strategy = new StrictConflictStrategy();
        private GenerationListener listener = GenerationListener.silent();
        private boolean requireStartSymbol;

        public Builder dfaBuilder(DfaTableBuilder v) { this.dfa = v; return this; }
        public Builder lalrBuilder(LalrTableBuilder v) { this.lalr = v; return this; }
        public Builder conflictStrategy(ConflictResolutionStrategy v) { this.strategy = v; return this; }
        public Builder listener(GenerationListener v) { this.listener = v; return this; }


        /** Makes a missing "Start Symbol" property an error instead of defaulting to the first rule. */
        public Builder requireStartSymbol(boolean v) { this.requireStartSymbol = v; return this; }

        /** @return the configured compiler */
        public GrammarCompiler build() {
            return new GrammarCompiler(dfa, lalr, strategy, listener, requireStartSymbol);
        }
    }

    /**
     * Compiles a grammar definition.
     *
     * @param def the definition
     * @return the compiled tables
     * @throws GrammarCompilationException if symbols are undefined or conflicts are unresolved
     */
    public CompiledGrammar compile(GrammarDefinition def) {
        listener.stageStarted("Symbol table");
        List<String> problems = new ArrayList<>();
        List<GrammarCompilationException.Problem> located = new ArrayList<>();
        List<Symbol> symbols = new ArrayList<>();
        symbols.add(Symbol.create(0, "EOF", SymbolKind.END_OF_FILE));
        symbols.add(Symbol.create(1, "Error", SymbolKind.ERROR));

        Map<String, Integer> terminalIds = new LinkedHashMap<>();
        Map<String, TerminalDef> declared = new LinkedHashMap<>();
        List<LexicalPattern> patterns = new ArrayList<>();
        for (TerminalDef t : def.terminals()) {
            int id = symbols.size();
            symbols.add(Symbol.create(id, t.name(), t.kind()));
            terminalIds.put(t.name(), id);
            declared.put(t.name(), t);
            if (!t.virtual() && t.regex() != null) {
                patterns.add(new LexicalPattern(id, t.name(), t.regex()));
            }
        }

        // Implicit literal terminals referenced from productions
        for (ProductionDef p : def.productions()) {
            for (SymbolRef r : p.body()) {
                if (r instanceof SymbolRef.TerminalRef) {
                    resolveTerminal(r.name(), terminalIds, declared, symbols, patterns);
                }
            }
        }

        // Nonterminals
        Map<String, Integer> nonTerminalIds = new LinkedHashMap<>();
        for (ProductionDef p : def.productions()) {
            if (!nonTerminalIds.containsKey(p.head())) {
                int id = symbols.size();
                symbols.add(Symbol.create(id, p.head(), SymbolKind.NON_TERMINAL));
                nonTerminalIds.put(p.head(), id);
            }
        }

        List<Production> productions = new ArrayList<>();
        for (ProductionDef p : def.productions()) {
            List<Integer> body = new ArrayList<>();
            for (SymbolRef r : p.body()) {
                if (r instanceof SymbolRef.TerminalRef) {
                    body.add(resolveTerminal(r.name(), terminalIds, declared, symbols, patterns));
                } else {
                    Integer id = findIgnoreCase(nonTerminalIds, r.name());
                    if (id == null) {
                        located.add(new GrammarCompilationException.Problem("Nonterminal '<" + r.name()
                                + ">' is used in a rule but is never defined", r.start(), r.end()));
                    } else {
                        body.add(id);
                    }
                }
            }
            productions.add(new Production(productions.size(), nonTerminalIds.get(p.head()), body));
        }

        int start = -1;
        if (def.startSymbol() == null || def.startSymbol().isBlank()) {
            if (nonTerminalIds.isEmpty()) {
                problems.add("The grammar has no rules");
            } else if (requireStartSymbol) {
                ProductionDef first = def.productions().get(0);
                located.add(new GrammarCompilationException.Problem("No start symbol specified", first.headStart(),
                        first.headEnd()));
            } else {
                String first = nonTerminalIds.keySet().iterator().next();
                listener.warning("No \"Start Symbol\" property; using <" + first + ">",
                        def.productions().get(0).headStart(), def.productions().get(0).headEnd());
                start = nonTerminalIds.get(first);
            }
        } else {
            Integer id = findIgnoreCase(nonTerminalIds, def.startSymbol());
            if (id == null) {
                problems.add("Start symbol <" + def.startSymbol() + "> is not defined by any rule");
            } else {
                start = id;
            }
        }

        List<LexicalGroup> groups = new ArrayList<>();
        resolveGroups(def, terminalIds, problems, groups);

        if (!problems.isEmpty() || !located.isEmpty()) {
            List<GrammarCompilationException.Problem> all = new ArrayList<>(located);
            problems.forEach(m -> all.add(new GrammarCompilationException.Problem(m, null, null)));
            throw GrammarCompilationException.ofProblems(all);
        }
        listener.stageCompleted("Symbol table", symbols.size() + " symbols, " + productions.size() + " productions");

        listener.stageStarted("Lexer DFA");
        DfaTables dfa = dfaBuilder.build(patterns, def.properties().caseSensitive(), listener);
        listener.stageCompleted("Lexer DFA", dfa.states().size() + " states, " + dfa.charSets().size() + " character sets");

        LalrTables lalr = lalrBuilder.build(new LalrInput(symbols, productions, start), strategy, listener);

        return CompiledGrammar.builder()
                .properties(def.properties())
                .symbols(symbols)
                .charSets(dfa.charSets())
                .productions(productions)
                .dfaStates(dfa.states())
                .lalrStates(lalr.states())
                .groups(groups)
                .startSymbol(start)
                .initialDfaState(dfa.initialState())
                .initialLalrState(lalr.initialState())
                .build();
    }

    private int resolveTerminal(String name, Map<String, Integer> terminalIds, Map<String, TerminalDef> declared,
                                List<Symbol> symbols, List<LexicalPattern> patterns) {
        Integer id = terminalIds.get(name);
        if (id != null) {
            return id;
        }
        id = findIgnoreCase(terminalIds, name);
        if (id != null && declared.keySet().stream().anyMatch(d -> d.equalsIgnoreCase(name))) {
            return id;
        }
        id = symbols.size();
        symbols.add(Symbol.create(id, name, SymbolKind.TERMINAL));
        terminalIds.put(name, id);
        patterns.add(new LexicalPattern(id, name, RegexNode.literal(name)));
        return id;
    }

    private static Integer findIgnoreCase(Map<String, Integer> map, String name) {
        Integer exact = map.get(name);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    private void resolveGroups(GrammarDefinition def, Map<String, Integer> terminalIds, List<String> problems,
                               List<LexicalGroup> out) {
        List<String> names = def.groups().stream().map(GroupDef::name).toList();
        for (GroupDef g : def.groups()) {
            Integer container = findIgnoreCase(terminalIds, g.container());
            Integer start = findIgnoreCase(terminalIds, g.start());
            Integer end = g.end() == null ? Integer.valueOf(-1) : findIgnoreCase(terminalIds, g.end());
            if (container == null || start == null || end == null) {
                problems.add("Group '" + g.name() + "' refers to an undefined symbol");
                continue;
            }
            Set<Integer> nesting = new LinkedHashSet<>();
            for (String n : g.nesting()) {
                if (n.equals(GroupDef.ALL)) {
                    for (int i = 0; i < names.size(); i++) {
                        nesting.add(i);
                    }
                } else {
                    int idx = -1;
                    for (int i = 0; i < names.size(); i++) {
                        if (names.get(i).equalsIgnoreCase(n)) {
                            idx = i;
                        }
                    }
                    if (idx < 0) {
                        problems.add("Group '" + g.name() + "' nests unknown group '" + n + "'");
                    } else {
                        nesting.add(idx);
                    }
                }
            }
            out.add(new LexicalGroup(g.name(), container, start, end,
                    g.advance() == null ? AdvanceMode.CHARACTER : g.advance(),
                    g.ending() == null ? EndingMode.CLOSED : g.ending(), new ArrayList<>(nesting)));
        }
    }
}
