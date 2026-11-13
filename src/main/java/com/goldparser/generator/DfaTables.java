package com.goldparser.generator;

import com.goldparser.model.CharSet;
import com.goldparser.model.DfaState;
import java.util.List;

/**
 * Output of a {@link DfaTableBuilder}.
 *
 * @param charSets     the character set table referenced by DFA edges
 * @param states       the DFA states
 * @param initialState index of the initial state
 */
public record DfaTables(List<CharSet> charSets, List<DfaState> states, int initialState) {
    public DfaTables {
        charSets = List.copyOf(charSets);
        states = List.copyOf(states);
    }
}
