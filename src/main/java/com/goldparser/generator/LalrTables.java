package com.goldparser.generator;

import com.goldparser.model.LalrState;
import java.util.List;

/**
 * Output of a {@link LalrTableBuilder}.
 *
 * @param states       the LALR states
 * @param initialState index of the initial state
 */
public record LalrTables(List<LalrState> states, int initialState) {
    public LalrTables {
        states = List.copyOf(states);
    }
}
