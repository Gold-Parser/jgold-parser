package com.goldparser.dot;

import java.util.ArrayList;
import java.util.List;

/**
 * A minimal builder for Graphviz DOT directed graphs. It knows the DOT syntax (quoting, attribute lists) and
 * nothing about automata, so any diagram can be built with it.
 */
public final class DotGraph {
    private static final String START_MARKER = "__start";

    private final String name;
    private final List<String> lines = new ArrayList<>();

    /** @param name the graph name */
    public DotGraph(String name) {
        this.name = name;
    }

    /**
     * Sets a graph-wide attribute, for example {@code rankdir=LR}.
     *
     * @return this graph
     */
    public DotGraph graph(String key, String value) {
        lines.add("  " + key + "=" + quote(value) + ";");
        return this;
    }

    /**
     * Sets the default attributes of all following nodes.
     *
     * @param attributes alternating keys and values
     * @return this graph
     */
    public DotGraph nodeDefaults(String... attributes) {
        lines.add("  node " + attributes(attributes) + ";");
        return this;
    }

    /**
     * Adds a node.
     *
     * @param id         the node's identifier
     * @param attributes alternating keys and values, for example {@code "label", "q0", "shape", "box"}
     * @return this graph
     */
    public DotGraph node(String id, String... attributes) {
        lines.add("  " + quote(id) + " " + attributes(attributes) + ";");
        return this;
    }

    /**
     * Adds an edge.
     *
     * @param from       source node id
     * @param to         target node id
     * @param attributes alternating keys and values
     * @return this graph
     */
    public DotGraph edge(String from, String to, String... attributes) {
        lines.add("  " + quote(from) + " -> " + quote(to) + (attributes.length == 0 ? "" : " " + attributes(attributes))
                + ";");
        return this;
    }

    /**
     * Marks {@code node} as the start node with an arrow that comes from nowhere.
     *
     * @return this graph
     */
    public DotGraph startsAt(String node) {
        lines.add("  " + quote(START_MARKER) + " [shape=point, label=\"\"];");
        return edge(START_MARKER, node);
    }

    /** @return the graph in DOT syntax */
    public String render() {
        return "digraph " + quote(name) + " {\n" + String.join("\n", lines) + "\n}\n";
    }

    /** @return {@code text} as a DOT string literal, with quotes, backslashes and line breaks escaped */
    public static String quote(String text) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> { }
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private static String attributes(String[] keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("attributes come as key/value pairs");
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            parts.add(keyValues[i] + "=" + quote(keyValues[i + 1]));
        }
        return "[" + String.join(", ", parts) + "]";
    }
}
