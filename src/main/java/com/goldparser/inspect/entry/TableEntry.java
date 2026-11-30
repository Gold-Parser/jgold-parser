package com.goldparser.inspect.entry;

import com.goldparser.inspect.table.NameResolver;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawRecord;
import com.goldparser.model.SymbolKind;
import java.util.Optional;
import java.util.OptionalInt;

/** A decoded record of a table file. Each kind of record is one implementation. */
public interface TableEntry {
    /** @return the record as it is stored */
    RawRecord source();

    /** @return the kind of record, which decides which report options show it */
    Section section();

    /**
     * @param names how to write references to other tables
     * @return how the record appears in a report
     */
    RecordView view(NameResolver names);

    /**
     * @param mode  how records are paired
     * @param names how to write references, so that renumbered tables still match
     * @return a key that is equal for the records of two files that are the same record
     */
    String matchKey(MatchMode mode, NameResolver names);

    /** @return the record's own index, if it has one */
    default OptionalInt index() {
        return OptionalInt.empty();
    }

    /** @return the symbol kind, for symbol records */
    default Optional<SymbolKind> symbolKind() {
        return Optional.empty();
    }

    /** @return the state number, for DFA and LALR state records */
    default OptionalInt stateNumber() {
        return OptionalInt.empty();
    }

    /** @return whether the record could not be decoded */
    default boolean isMalformed() {
        return false;
    }

    /** @param tables where the decoded content is collected */
    default void registerIn(Tables.Builder tables) {
        // most records contribute nothing to the lookup tables
    }
}
