package com.goldparser.inspect.check;

import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.entry.TableEntry;

/** Every record has the fields its type needs. */
public final class MalformedRecordRule implements IntegrityRule {
    @Override
    public void check(InspectedTable table, Findings findings) {
        for (TableEntry e : table.entries()) {
            if (e.isMalformed()) {
                findings.add("Malformed record", "record " + e.source().number() + " '" + e.source().type()
                        + "' at byte " + e.source().offset());
            }
        }
    }
}
