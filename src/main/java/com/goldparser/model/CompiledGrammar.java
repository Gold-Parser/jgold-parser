package com.goldparser.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The immutable, serializable result of compiling a grammar: symbol table, character sets, productions,
 * lexer DFA, LALR(1) tables and lexical groups. This is the GOLD "Compiled Grammar Table" abstraction;
 * the runtime engine depends only on this model, never on how it was produced or stored.
 */
public final class CompiledGrammar {
    private final GrammarProperties properties;
    private final List<Symbol> symbols;
    private final List<CharSet> charSets;
    private final List<Production> productions;
    private final List<DfaState> dfaStates;
    private final List<LalrState> lalrStates;
    private final List<LexicalGroup> groups;
    private final int startSymbol;
    private final int initialDfaState;
    private final int initialLalrState;

    private final int eofSymbol;
    private final int errorSymbol;
    private final Map<Integer, LexicalGroup> groupByStart = new HashMap<>();

    private CompiledGrammar(Builder b) {
        this.properties = Objects.requireNonNull(b.properties, "properties");
        this.symbols = List.copyOf(b.symbols);
        this.charSets = List.copyOf(b.charSets);
        this.productions = List.copyOf(b.productions);
        this.dfaStates = List.copyOf(b.dfaStates);
        this.lalrStates = List.copyOf(b.lalrStates);
        this.groups = List.copyOf(b.groups);
        this.startSymbol = b.startSymbol;
        this.initialDfaState = b.initialDfaState;
        this.initialLalrState = b.initialLalrState;
        int eof = -1;
        int err = -1;
        for (Symbol s : symbols) {
            if (s.kind() == SymbolKind.END_OF_FILE) {
                eof = s.index();
            } else if (s.kind() == SymbolKind.ERROR) {
                err = s.index();
            }
        }
        this.eofSymbol = eof;
        this.errorSymbol = err;
        validate();
        for (LexicalGroup g : groups) {
            groupByStart.put(g.startSymbol(), g);
        }
    }

    private void validate() {
        if (eofSymbol < 0 || errorSymbol < 0) {
            throw new IllegalArgumentException("Grammar must define EOF and Error symbols");
        }
        for (int i = 0; i < symbols.size(); i++) {
            if (symbols.get(i).index() != i) {
                throw new IllegalArgumentException("Symbol #" + i + " has index " + symbols.get(i).index());
            }
        }
        check(startSymbol, symbols.size(), "start symbol");
        check(initialDfaState, dfaStates.size(), "initial DFA state");
        check(initialLalrState, lalrStates.size(), "initial LALR state");
        for (Production p : productions) {
            check(p.head(), symbols.size(), "production head");
            p.body().forEach(s -> check(s, symbols.size(), "production symbol"));
        }
        for (DfaState d : dfaStates) {
            if (d.accepting()) {
                check(d.acceptSymbol(), symbols.size(), "DFA accept symbol");
            }
            d.edges().forEach(e -> {
                check(e.charSetIndex(), charSets.size(), "DFA char set");
                check(e.target(), dfaStates.size(), "DFA target");
            });
        }
        for (LalrState l : lalrStates) {
            for (LalrAction a : l.actions()) {
                check(a.symbolId(), symbols.size(), "LALR symbol");
                switch (a) {
                    case LalrAction.Shift s -> check(s.target(), lalrStates.size(), "shift target");
                    case LalrAction.Goto g -> check(g.target(), lalrStates.size(), "goto target");
                    case LalrAction.Reduce r -> check(r.target(), productions.size(), "reduce production");
                    case LalrAction.Accept x -> { }
                }
            }
        }
        for (LexicalGroup g : groups) {
            check(g.startSymbol(), symbols.size(), "group start");
            if (g.endSymbol() >= 0) {
                check(g.endSymbol(), symbols.size(), "group end");
            }
            if (g.containerSymbol() >= 0) {
                check(g.containerSymbol(), symbols.size(), "group container");
            }
            g.nesting().forEach(n -> check(n, groups.size(), "group nesting"));
        }
    }

    private static void check(int index, int size, String what) {
        if (index < 0 || index >= size) {
            throw new IllegalArgumentException("Invalid " + what + ": " + index + " (size " + size + ")");
        }
    }

    /** @return descriptive properties */
    public GrammarProperties properties() { return properties; }
    /** @return the symbol table */
    public List<Symbol> symbols() { return symbols; }
    /** @return the symbol with the given index */
    public Symbol symbol(int index) { return symbols.get(index); }
    /** @return the character set table */
    public List<CharSet> charSets() { return charSets; }
    /** @return the character set with the given index */
    public CharSet charSet(int index) { return charSets.get(index); }
    /** @return the production table */
    public List<Production> productions() { return productions; }
    /** @return the production with the given index */
    public Production production(int index) { return productions.get(index); }
    /** @return the lexer DFA states */
    public List<DfaState> dfaStates() { return dfaStates; }
    /** @return the DFA state with the given index */
    public DfaState dfaState(int index) { return dfaStates.get(index); }
    /** @return the LALR states */
    public List<LalrState> lalrStates() { return lalrStates; }
    /** @return the LALR state with the given index */
    public LalrState lalrState(int index) { return lalrStates.get(index); }
    /** @return the lexical groups */
    public List<LexicalGroup> groups() { return groups; }
    /** @return index of the grammar's start symbol */
    public int startSymbolIndex() { return startSymbol; }
    /** @return index of the initial DFA state */
    public int initialDfaState() { return initialDfaState; }
    /** @return index of the initial LALR state */
    public int initialLalrState() { return initialLalrState; }
    /** @return the end-of-input symbol */
    public Symbol eofSymbol() { return symbols.get(eofSymbol); }
    /** @return the lexical error symbol */
    public Symbol errorSymbol() { return symbols.get(errorSymbol); }

    /**
     * @param startSymbolIndex symbol index of a group start
     * @return the group that starts with that symbol
     */
    public Optional<LexicalGroup> groupByStart(int startSymbolIndex) {
        return Optional.ofNullable(groupByStart.get(startSymbolIndex));
    }

    /**
     * @param name symbol name (without angle brackets), compared case-insensitively
     * @return the first symbol with that name
     */
    public Optional<Symbol> symbolByName(String name) {
        return symbols.stream().filter(s -> s.name().equalsIgnoreCase(name)).findFirst();
    }

    /**
     * @param p a production
     * @return BNF text such as {@code <Add Exp> ::= <Add Exp> '+' <Mult Exp>}
     */
    public String format(Production p) {
        StringBuilder sb = new StringBuilder(symbol(p.head()).displayName()).append(" ::=");
        if (p.isEmpty()) {
            sb.append(" <>");
        }
        p.body().forEach(i -> sb.append(' ').append(symbol(i).displayName()));
        return sb.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CompiledGrammar g
                && properties.equals(g.properties) && symbols.equals(g.symbols)
                && charSets.equals(g.charSets) && productions.equals(g.productions)
                && dfaStates.equals(g.dfaStates) && lalrStates.equals(g.lalrStates)
                && groups.equals(g.groups) && startSymbol == g.startSymbol
                && initialDfaState == g.initialDfaState && initialLalrState == g.initialLalrState;
    }

    @Override
    public int hashCode() {
        return Objects.hash(properties, symbols, charSets, productions, dfaStates, lalrStates, groups,
                startSymbol, initialDfaState, initialLalrState);
    }

    @Override
    public String toString() {
        return "CompiledGrammar[" + properties.name() + ": " + symbols.size() + " symbols, "
                + productions.size() + " productions, " + dfaStates.size() + " DFA states, "
                + lalrStates.size() + " LALR states]";
    }

    /** @return a new builder */
    public static Builder builder() {
        return new Builder();
    }

    /** Fluent builder for {@link CompiledGrammar}; validation happens in {@link #build()}. */
    public static final class Builder {
        private GrammarProperties properties = new GrammarProperties("", "", "", "", false);
        private List<Symbol> symbols = List.of();
        private List<CharSet> charSets = List.of();
        private List<Production> productions = List.of();
        private List<DfaState> dfaStates = List.of();
        private List<LalrState> lalrStates = List.of();
        private List<LexicalGroup> groups = List.of();
        private int startSymbol;
        private int initialDfaState;
        private int initialLalrState;

        public Builder properties(GrammarProperties v) { this.properties = v; return this; }
        public Builder symbols(List<Symbol> v) { this.symbols = v; return this; }
        public Builder charSets(List<CharSet> v) { this.charSets = v; return this; }
        public Builder productions(List<Production> v) { this.productions = v; return this; }
        public Builder dfaStates(List<DfaState> v) { this.dfaStates = v; return this; }
        public Builder lalrStates(List<LalrState> v) { this.lalrStates = v; return this; }
        public Builder groups(List<LexicalGroup> v) { this.groups = v; return this; }
        public Builder startSymbol(int v) { this.startSymbol = v; return this; }
        public Builder initialDfaState(int v) { this.initialDfaState = v; return this; }
        public Builder initialLalrState(int v) { this.initialLalrState = v; return this; }

        /**
         * @return the validated, immutable grammar
         * @throws IllegalArgumentException if any table references an out-of-range index
         */
        public CompiledGrammar build() {
            return new CompiledGrammar(this);
        }
    }
}
