package com.goldparser.lsp.json;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Read access to a parsed JSON object with typed getters; a missing or mistyped member reads as absent. */
public final class JsonObject {
    private static final JsonObject EMPTY = new JsonObject(Map.of());

    private final Map<String, Object> map;

    JsonObject(Map<String, Object> map) {
        this.map = map;
    }

    /** @return an object without members */
    public static JsonObject empty() {
        return EMPTY;
    }

    /** @return the members as a plain map */
    public Map<String, Object> asMap() {
        return Collections.unmodifiableMap(map);
    }

    /** @return the raw value of a member, {@code null} if absent or {@code null} */
    public Object get(String name) {
        return map.get(name);
    }

    /** @return whether the member exists (even with the value {@code null}) */
    public boolean has(String name) {
        return map.containsKey(name);
    }

    /** @return the string member, if present */
    public Optional<String> string(String name) {
        return map.get(name) instanceof String s ? Optional.of(s) : Optional.empty();
    }

    /** @return the integer member, if present and a number */
    public Optional<Integer> integer(String name) {
        return map.get(name) instanceof Number n ? Optional.of(n.intValue()) : Optional.empty();
    }

    /** @return the boolean member, or {@code fallback} */
    public boolean bool(String name, boolean fallback) {
        return map.get(name) instanceof Boolean b ? b : fallback;
    }

    /** @return the object member, or an empty object when absent */
    @SuppressWarnings("unchecked")
    public JsonObject object(String name) {
        return map.get(name) instanceof Map<?, ?> m ? new JsonObject((Map<String, Object>) m) : EMPTY;
    }

    /** @return the array member's objects (other items are skipped); empty when absent */
    @SuppressWarnings("unchecked")
    public List<JsonObject> objects(String name) {
        List<JsonObject> out = new ArrayList<>();
        if (map.get(name) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    out.add(new JsonObject((Map<String, Object>) m));
                }
            }
        }
        return out;
    }

    /** @return the array member's strings; empty when absent */
    public List<String> strings(String name) {
        List<String> out = new ArrayList<>();
        if (map.get(name) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String s) {
                    out.add(s);
                }
            }
        }
        return out;
    }
}
