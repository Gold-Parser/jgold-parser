package com.goldparser.template.pebble;

import io.pebbletemplates.pebble.extension.Filter;
import io.pebbletemplates.pebble.template.EvaluationContext;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * A Pebble filter that rewrites text. Applied to a collection it rewrites every element and returns the new list,
 * so {@code {{ rule.idParts | PascalCase | join("_") }}} works.
 */
final class TextFilter implements Filter {
    private final UnaryOperator<String> conversion;

    TextFilter(UnaryOperator<String> conversion) {
        this.conversion = conversion;
    }

    @Override
    public Object apply(Object input, Map<String, Object> args, PebbleTemplate self, EvaluationContext context,
                        int lineNumber) {
        if (input == null) {
            return null;
        }
        if (input instanceof Iterable<?> items) {
            List<String> converted = new ArrayList<>();
            for (Object item : items) {
                converted.add(item == null ? null : conversion.apply(item.toString()));
            }
            return converted;
        }
        return conversion.apply(input.toString());
    }

    @Override
    public List<String> getArgumentNames() {
        return null; // these filters take no arguments
    }
}
