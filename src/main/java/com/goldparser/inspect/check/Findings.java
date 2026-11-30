package com.goldparser.inspect.check;

import com.goldparser.inspect.tree.TreeNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The problems an integrity check found, grouped by kind. */
public final class Findings {
    private final Map<String, List<String>> byKind = new LinkedHashMap<>();

    /**
     * @param kind    the kind of problem
     * @param message what is wrong
     */
    public void add(String kind, String message) {
        byKind.computeIfAbsent(kind, k -> new ArrayList<>()).add(message);
    }

    /**
     * @param where where the reference is
     * @param what  what it refers to
     * @param index the index that has no entry
     */
    public void dangling(String where, String what, int index) {
        add("Dangling index", where + " refers to " + what + " " + index + ", which does not exist");
    }

    /** @return whether nothing was found */
    public boolean isEmpty() {
        return byKind.isEmpty();
    }

    /**
     * Adds the findings below {@code parent}.
     *
     * @param parent the node to add to
     * @param limit  at most this many findings per kind
     */
    public void appendTo(TreeNode parent, int limit) {
        byKind.forEach((kind, messages) -> {
            TreeNode k = parent.add(kind + " (" + messages.size() + ")");
            messages.stream().limit(limit).forEach(k::add);
            if (messages.size() > limit) {
                k.add("… and " + (messages.size() - limit) + " more (use --check-all)");
            }
        });
    }
}
