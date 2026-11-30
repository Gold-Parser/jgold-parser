package com.goldparser.inspect.table;

import com.goldparser.model.CharSet;
import com.goldparser.model.DfaState;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.List;

/**
 * The tables of a file, found by index. Unlike {@link com.goldparser.model.CompiledGrammar}, which exists only for
 * a grammar that is complete and consistent, this keeps whatever the file holds, including indices that point
 * nowhere, so that the inspector can report them.
 */
public final class Tables {
    private final Map<Integer, Symbol> symbols;
    private final Map<Integer, CharSet> charSets;
    private final Map<Integer, Production> productions;
    private final Map<Integer, DfaState> dfaStates;
    private final Map<Integer, List<LalrAction>> lalrStates;
    private final Map<Integer, LexicalGroup> groups;
    private final Map<String, Integer> duplicates;
    private final int[] declaredCounts;
    private final OptionalInt initialDfa;
    private final OptionalInt initialLalr;
    private final OptionalInt startSymbol;

    private Tables(Builder b) {
        this.symbols = b.symbols;
        this.charSets = b.charSets;
        this.productions = b.productions;
        this.dfaStates = b.dfaStates;
        this.lalrStates = b.lalrStates;
        this.groups = b.groups;
        this.duplicates = b.duplicates;
        this.declaredCounts = b.declaredCounts;
        this.initialDfa = b.initialDfa;
        this.initialLalr = b.initialLalr;
        this.startSymbol = b.startSymbol;
    }

    /** @return a builder */
    public static Builder builder() {
        return new Builder();
    }

    /** @return symbols by index */
    public Map<Integer, Symbol> symbols() { return Collections.unmodifiableMap(symbols); }

    /** @return character sets by index */
    public Map<Integer, CharSet> charSets() { return Collections.unmodifiableMap(charSets); }

    /** @return rules by index */
    public Map<Integer, Production> productions() { return Collections.unmodifiableMap(productions); }

    /** @return DFA states by number */
    public Map<Integer, DfaState> dfaStates() { return Collections.unmodifiableMap(dfaStates); }

    /** @return the actions of each LALR state by number, in file order */
    public Map<Integer, List<LalrAction>> lalrStates() { return Collections.unmodifiableMap(lalrStates); }

    /** @return lexical groups by index */
    public Map<Integer, LexicalGroup> groups() { return Collections.unmodifiableMap(groups); }

    /** @return what was declared twice, as "kind index" with the number of extra declarations */
    public Map<String, Integer> duplicates() { return Collections.unmodifiableMap(duplicates); }

    /** @return the counts of the table-count record in its order, empty if the file has none */
    public int[] declaredCounts() { return declaredCounts.clone(); }

    /** @return the initial DFA state, if the file names one */
    public OptionalInt initialDfa() { return initialDfa; }

    /** @return the initial LALR state, if the file names one */
    public OptionalInt initialLalr() { return initialLalr; }

    /** @return the start symbol named by the CGT parameters, if any */
    public OptionalInt startSymbol() { return startSymbol; }

    /**
     * @param symbol a symbol index
     * @return the symbol
     */
    public Optional<Symbol> symbol(int symbol) { return Optional.ofNullable(symbols.get(symbol)); }

    /**
     * @param nonTerminal a symbol index
     * @return how many rules have it as their head
     */
    public int ruleCount(int nonTerminal) {
        return (int) productions.values().stream().filter(p -> p.head() == nonTerminal).count();
    }

    /** @return the rules in index order */
    public Collection<Production> allProductions() { return productions.values(); }

    /** Collects the tables while the records are decoded. */
    public static final class Builder {
        private final Map<Integer, Symbol> symbols = new TreeMap<>();
        private final Map<Integer, CharSet> charSets = new TreeMap<>();
        private final Map<Integer, Production> productions = new TreeMap<>();
        private final Map<Integer, DfaState> dfaStates = new TreeMap<>();
        private final Map<Integer, List<LalrAction>> lalrStates = new TreeMap<>();
        private final Map<Integer, LexicalGroup> groups = new TreeMap<>();
        private final Map<String, Integer> duplicates = new LinkedHashMap<>();
        private int[] declaredCounts = new int[0];
        private OptionalInt initialDfa = OptionalInt.empty();
        private OptionalInt initialLalr = OptionalInt.empty();
        private OptionalInt startSymbol = OptionalInt.empty();

        /** @param i index @param v the symbol @return this */
        public Builder symbol(int i, Symbol v) { return put(symbols, "symbol", i, v); }

        /** @param i index @param v the set @return this */
        public Builder charSet(int i, CharSet v) { return put(charSets, "character set", i, v); }

        /** @param i index @param v the rule @return this */
        public Builder production(int i, Production v) { return put(productions, "rule", i, v); }

        /** @param i number @param v the state @return this */
        public Builder dfaState(int i, DfaState v) { return put(dfaStates, "DFA state", i, v); }

        /** @param i number @param v the actions @return this */
        public Builder lalrState(int i, List<LalrAction> v) { return put(lalrStates, "LALR state", i, v); }

        /** @param i index @param v the group @return this */
        public Builder group(int i, LexicalGroup v) { return put(groups, "group", i, v); }

        /** @param counts declared table sizes @return this */
        public Builder declaredCounts(int[] counts) {
            this.declaredCounts = counts.clone();
            return this;
        }

        /** @param dfa initial DFA state @param lalr initial LALR state @return this */
        public Builder initialStates(int dfa, int lalr) {
            this.initialDfa = OptionalInt.of(dfa);
            this.initialLalr = OptionalInt.of(lalr);
            return this;
        }

        /** @param symbol the start symbol @return this */
        public Builder startSymbol(int symbol) {
            this.startSymbol = OptionalInt.of(symbol);
            return this;
        }

        private <V> Builder put(Map<Integer, V> map, String what, int index, V value) {
            if (map.put(index, value) != null) {
                duplicates.merge(what + " " + index, 1, Integer::sum);
            }
            return this;
        }

        /** @return the tables */
        public Tables build() {
            return new Tables(this);
        }
    }
}
