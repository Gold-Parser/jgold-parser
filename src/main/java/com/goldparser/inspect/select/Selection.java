package com.goldparser.inspect.select;

import com.goldparser.inspect.entry.Section;
import com.goldparser.inspect.entry.TableEntry;
import com.goldparser.model.SymbolKind;
import java.util.EnumSet;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Decides what a report shows. With no facet chosen everything is shown, the summary included; {@link Facet#ALL}
 * shows everything but the summary.
 */
public final class Selection {
    private final Set<Facet> facets;
    private final OptionalInt state;

    /**
     * @param facets the chosen facets; empty for everything
     * @param state  restricts DFA and LALR states to this number, if present
     */
    public Selection(Set<Facet> facets, OptionalInt state) {
        this.facets = facets.isEmpty() ? EnumSet.noneOf(Facet.class) : EnumSet.copyOf(facets);
        this.state = state;
    }

    /** @return a selection that shows everything */
    public static Selection everything() {
        return new Selection(Set.of(), OptionalInt.empty());
    }

    private boolean nothingChosen() {
        return facets.isEmpty();
    }

    private boolean showsAll() {
        return nothingChosen() || facets.contains(Facet.ALL);
    }

    /** @return whether the summary is shown */
    public boolean showsSummary() {
        return nothingChosen() || facets.contains(Facet.SUMMARY);
    }

    /** @return whether the derived flags are shown */
    public boolean showsFlags() {
        return showsAll() || facets.contains(Facet.FLAGS);
    }

    /** @return whether the integrity check is shown */
    public boolean showsCheck() {
        return showsAll() || facets.contains(Facet.CHECK);
    }

    /**
     * @param entry a record
     * @return whether the report shows it
     */
    public boolean accepts(TableEntry entry) {
        Section section = entry.section();
        boolean stateMatches = state.isEmpty() || entry.stateNumber().equals(state);
        return switch (section) {
            case SUMMARY -> showsSummary();
            case OTHER -> showsAll();
            case PARAMETERS -> showsAll() || facets.contains(Facet.PARAMETERS);
            case SYMBOLS -> showsAll() || facets.contains(Facet.SYMBOLS) || acceptsSymbolKind(entry);
            case GROUPS -> showsAll() || facets.contains(Facet.GROUPS);
            case RULES -> showsAll() || facets.contains(Facet.RULES);
            case CHARSETS -> state.isEmpty() && (showsAll() || facets.contains(Facet.DFA));
            case DFA -> stateMatches && (showsAll() || facets.contains(Facet.DFA));
            case LALR -> stateMatches && (showsAll() || facets.contains(Facet.LALR));
            case INITIAL -> showsAll() || facets.contains(Facet.DFA) || facets.contains(Facet.LALR);
        };
    }

    private boolean acceptsSymbolKind(TableEntry entry) {
        SymbolKind kind = entry.symbolKind().orElse(SymbolKind.ERROR);
        boolean nonTerminal = kind == SymbolKind.NON_TERMINAL;
        boolean special = kind == SymbolKind.END_OF_FILE || kind == SymbolKind.ERROR;
        return nonTerminal ? facets.contains(Facet.NONTERMINALS) : !special && facets.contains(Facet.TERMINALS);
    }
}
