package com.goldparser.decompile;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Turns the names in a compiled grammar into names that the GOLD meta-language can write, and keeps them unique
 * (names are compared without regard to case, as the grammar compiler does).
 */
final class GrammarNames {
    /** Characters that end a name in grammar source. */
    private static final String STOPPERS = "'\"{}[]()|=*+?!<>-";

    private final Set<String> used = new HashSet<>();

    /** @return whether no name that differs from {@code name} only in case was handed out */
    boolean isFree(String name) {
        return !used.contains(key(name));
    }

    /** Marks {@code name} as taken. */
    void take(String name) {
        used.add(key(name));
    }

    /**
     * @param wanted a name that can be written in grammar source
     * @return {@code wanted}, or with {@code _2}, {@code _3}, ... appended if it is taken; the result is now taken
     */
    String unique(String wanted) {
        String name = wanted;
        for (int n = 2; !isFree(name); n++) {
            name = wanted + "_" + n;
        }
        take(name);
        return name;
    }

    /**
     * @param raw      a terminal name
     * @param fallback the name to use if nothing of {@code raw} can be kept
     * @return a name that can be declared on the left of {@code =}: words separated by single spaces, without
     *         characters that end a word; it does not end in {@code Start}, {@code End} or {@code Line}, which would
     *         make it part of a lexical group
     */
    static String declarable(String raw, String fallback) {
        StringBuilder sb = new StringBuilder();
        for (char c : raw.toCharArray()) {
            boolean bad = STOPPERS.indexOf(c) >= 0 || Character.isISOControl(c) || Character.isWhitespace(c) && c != ' ';
            sb.append(bad ? '_' : c);
        }
        String name = sb.toString().trim().replaceAll(" +", " ").replace("::=", "_").replace("@=", "_");
        if (name.isEmpty() || name.chars().allMatch(c -> c == '_')) {
            return fallback;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(" start") || lower.endsWith(" end") || lower.endsWith(" line")) {
            int space = name.lastIndexOf(' ');
            name = name.substring(0, space) + "_" + name.substring(space + 1);
        }
        return name;
    }

    /** @return {@link #declarable} without spaces: the form that the {@code "Virtual Terminals"} property can list */
    static String spaceless(String raw, String fallback) {
        return declarable(raw, fallback).replace(' ', '_');
    }

    /** @return {@code raw} as the name of a nonterminal: it may not contain {@code <}, {@code >} or line breaks */
    static String nonTerminal(String raw, String fallback) {
        String name = raw.replaceAll("[<>\\r\\n]", "_").trim();
        return name.isEmpty() ? fallback : name;
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
