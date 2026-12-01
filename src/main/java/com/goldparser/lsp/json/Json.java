package com.goldparser.lsp.json;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small dependency-free JSON codec for the language server. Values are plain Java objects: maps, lists, strings,
 * numbers, booleans and {@code null}; {@link JsonObject} wraps a parsed object for typed reading.
 */
public final class Json {
    private Json() { }

    /**
     * @param text JSON text
     * @return the value: {@link JsonObject}, {@code List}, {@code String}, {@code Long}, {@code Double},
     *         {@code Boolean} or {@code null}
     * @throws IllegalArgumentException if the text is not valid JSON
     */
    @SuppressWarnings("unchecked")
    public static Object parse(String text) {
        Object value = new JsonParser(text).parseDocument();
        return value instanceof Map<?, ?> m ? new JsonObject((Map<String, Object>) m) : value;
    }

    /**
     * @param text JSON text holding an object
     * @return that object
     * @throws IllegalArgumentException if the text is not a JSON object
     */
    public static JsonObject parseObject(String text) {
        if (parse(text) instanceof JsonObject o) {
            return o;
        }
        throw new IllegalArgumentException("Expected a JSON object");
    }

    /**
     * @param value a map, list, string, number, boolean, {@link JsonObject} or {@code null} (nested freely)
     * @return compact JSON text
     */
    public static String write(Object value) {
        return new JsonWriter().write(value);
    }

    /**
     * @param keysAndValues alternating member names and values; members whose value is {@code null} are kept
     * @return an insertion-ordered map, for building a JSON object
     */
    public static Map<String, Object> object(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int k = 0; k + 1 < keysAndValues.length; k += 2) {
            map.put((String) keysAndValues[k], keysAndValues[k + 1]);
        }
        return map;
    }

    /** @return the items as a JSON array */
    public static List<Object> array(Object... items) {
        return List.of(items);
    }
}
