package com.goldparser.inspect.diff;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.entry.MatchMode;
import com.goldparser.inspect.entry.Section;
import com.goldparser.inspect.entry.TableEntry;
import com.goldparser.inspect.select.Selection;
import com.goldparser.inspect.table.NameResolver;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** The records of one file that a report shows, by section and by the key that pairs them with the other file. */
final class EntryIndex {
    private final Map<Section, Map<String, TableEntry>> entries = new EnumMap<>(Section.class);

    EntryIndex(InspectedTable table, Selection selection, MatchMode mode, NameResolver names) {
        for (TableEntry e : table.entries()) {
            if (selection.accepts(e)) {
                Map<String, TableEntry> section = entries.computeIfAbsent(e.section(), s -> new LinkedHashMap<>());
                String key = e.matchKey(mode, names);
                for (int n = 2; section.containsKey(key); n++) {
                    key = e.matchKey(mode, names) + "#" + n;   // a key that occurs twice is paired in file order
                }
                section.put(key, e);
            }
        }
    }

    Map<String, TableEntry> section(Section section) {
        return entries.getOrDefault(section, Map.of());
    }
}
