package com.goldparser.inspect.entry;

import com.goldparser.io.RawRecord;
import com.goldparser.io.TableFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Decodes records by their type letter. Supporting another record type means registering one more decoder; the
 * rest of the inspector works on {@link TableEntry} and does not change.
 */
public final class EntryDecoder {
    private record Registration(Section section, Function<RawRecord, TableEntry> decoder) { }

    private final Map<Character, Registration> byType = new HashMap<>();

    /**
     * @param type    a record type letter
     * @param section the section the records belong to, also when they turn out malformed
     * @param decoder builds the entry, and throws a {@link RuntimeException} if the record is malformed
     * @return this decoder
     */
    public EntryDecoder register(char type, Section section, Function<RawRecord, TableEntry> decoder) {
        byType.put(type, new Registration(section, decoder));
        return this;
    }

    /**
     * @param format the file format
     * @return a decoder for the records of GOLD's own formats
     */
    public static EntryDecoder forFormat(TableFormat format) {
        EntryDecoder d = new EntryDecoder()
                .register('S', Section.SYMBOLS, SymbolEntry::from)
                .register('R', Section.RULES, RuleEntry::from)
                .register('I', Section.INITIAL, InitialStatesEntry::from)
                .register('D', Section.DFA, DfaStateEntry::from)
                .register('L', Section.LALR, LalrStateEntry::from);
        if (format == TableFormat.EGT) {
            return d.register('p', Section.PARAMETERS, PropertyEntry::from)
                    .register('t', Section.SUMMARY, CountsEntry::from)
                    .register('c', Section.CHARSETS, CharSetEntry::fromEgt)
                    .register('g', Section.GROUPS, GroupEntry::from);
        }
        return d.register('P', Section.PARAMETERS, ParametersEntry::from)
                .register('T', Section.SUMMARY, CountsEntry::from)
                .register('C', Section.CHARSETS, CharSetEntry::fromCgt);
    }

    /**
     * @param record a record
     * @return its entry: malformed or unknown ones are entries too, so no record is lost
     */
    public TableEntry decode(RawRecord record) {
        Registration r = byType.get(record.type());
        if (r == null) {
            return new UnknownEntry(record);
        }
        try {
            return r.decoder().apply(record);
        } catch (RuntimeException e) {
            return new MalformedEntry(record, r.section(), String.valueOf(e.getMessage()));
        }
    }

    /**
     * @param records records in file order
     * @return their entries in the same order
     */
    public List<TableEntry> decodeAll(List<RawRecord> records) {
        return records.stream().map(this::decode).toList();
    }
}
