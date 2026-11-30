package com.goldparser.inspect.report;

/**
 * How a report is laid out.
 *
 * @param grouped  list records by kind instead of in file order
 * @param raw      show the raw fields of each record
 * @param byName   write names instead of bare indices
 * @param fullSets write character sets in full
 * @param checkAll list every finding of the integrity check
 */
public record ReportOptions(boolean grouped, boolean raw, boolean byName, boolean fullSets, boolean checkAll) {
    /** @return the defaults: file order, names, shortened sets, no raw fields */
    public static ReportOptions defaults() {
        return new ReportOptions(false, false, true, false, false);
    }
}
