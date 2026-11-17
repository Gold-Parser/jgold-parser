package com.goldparser.template.pebble;

import com.goldparser.template.Xml;
import io.pebbletemplates.pebble.extension.AbstractExtension;
import io.pebbletemplates.pebble.extension.Filter;
import io.pebbletemplates.pebble.extension.Function;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pebble extension adding the naming-convention filters {@code ProperCase}, {@code Uppercase},
 * {@code Lowercase}, {@code PascalCase}, {@code CamelCase}, {@code KebabCase}, {@code KebabUpperCase},
 * {@code SnakeCase} and {@code SnakeUpperCase} (see {@link CaseConversions}), plus {@code Capitalized} (first letter
 * upper, the rest lower, without splitting words: GOLD's Propercase for identifiers) and {@code XmlEscape}; and the
 * function {@code col(n)}, which pads the output line with spaces up to column {@code n}.
 */
public final class GoldPebbleExtension extends AbstractExtension {
    private final Map<String, Filter> filters = new LinkedHashMap<>();

    /** Creates the extension. */
    public GoldPebbleExtension() {
        filters.put("ProperCase", new TextFilter(CaseConversions::properCase));
        filters.put("Uppercase", new TextFilter(CaseConversions::uppercase));
        filters.put("Lowercase", new TextFilter(CaseConversions::lowercase));
        filters.put("PascalCase", new TextFilter(CaseConversions::pascalCase));
        filters.put("CamelCase", new TextFilter(CaseConversions::camelCase));
        filters.put("KebabCase", new TextFilter(CaseConversions::kebabCase));
        filters.put("KebabUpperCase", new TextFilter(CaseConversions::kebabUpperCase));
        filters.put("SnakeCase", new TextFilter(CaseConversions::snakeCase));
        filters.put("SnakeUpperCase", new TextFilter(CaseConversions::snakeUpperCase));
        filters.put("Capitalized", new TextFilter(CaseConversions::capitalized));
        filters.put("XmlEscape", new TextFilter(Xml::escape));
    }

    @Override
    public Map<String, Filter> getFilters() {
        return filters;
    }

    @Override
    public Map<String, Function> getFunctions() {
        return Map.of("col", new ColumnFunction());
    }
}
