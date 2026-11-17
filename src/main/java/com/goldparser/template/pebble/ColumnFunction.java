package com.goldparser.template.pebble;

import io.pebbletemplates.pebble.extension.Function;
import io.pebbletemplates.pebble.template.EvaluationContext;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import java.util.List;
import java.util.Map;

/** The Pebble function {@code col(n)}: pads the current output line with spaces up to column {@code n}. */
final class ColumnFunction implements Function {
    @Override
    public Object execute(Map<String, Object> args, PebbleTemplate self, EvaluationContext context, int lineNumber) {
        Object column = args.get("column");
        if (!(column instanceof Number)) {
            throw new io.pebbletemplates.pebble.error.PebbleException(null,
                    "col() needs a column number, e.g. {{ col(40) }}", lineNumber, self.getName());
        }
        return ColumnMarkers.marker(((Number) column).intValue());
    }

    @Override
    public List<String> getArgumentNames() {
        return List.of("column");
    }
}
