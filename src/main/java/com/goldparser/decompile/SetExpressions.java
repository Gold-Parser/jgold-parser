package com.goldparser.decompile;

import com.goldparser.grammar.PredefinedCharSets;
import com.goldparser.model.CharSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Writes character sets in GOLD syntax, reusing the predefined sets ({@code {Letter}}, {@code {Printable}}, ...)
 * wherever they describe a set, in full or with a few characters added or taken away. A set that needs more than
 * one term gets a name of its own ({@code {Set 1}}), whose definition is listed by {@link #definitions()}.
 */
final class SetExpressions {
    private static final int MAX_LISTED_CHARS = 24;
    private static final int MAX_ADJUSTED_CHARS = 12;
    private static final int MIN_PREDEFINED_GAIN = 3;

    private record Predefined(String name, CharSet set) { }

    private final List<Predefined> predefined = new ArrayList<>();
    private final Map<CharSet, String> exact = new HashMap<>();
    private final Map<CharSet, String> named = new LinkedHashMap<>();
    private final Map<String, String> definitions = new LinkedHashMap<>();

    SetExpressions() {
        for (String name : PredefinedCharSets.names()) {
            CharSet set = PredefinedCharSets.find(name).orElseThrow();
            predefined.add(new Predefined(name, set));
            exact.putIfAbsent(set, name);
        }
    }

    /** @return the sets that got a name, as {@code name -> expression}, in the order they were needed */
    Map<String, String> definitions() {
        return definitions;
    }

    /**
     * @param set a non-empty set
     * @return a term that stands for it in a pattern: {@code {Letter}}, {@code [abc]} or {@code {Set 1}}
     */
    String reference(CharSet set) {
        String name = exact.get(set);
        if (name != null) {
            return "{" + name + "}";
        }
        Optional<String> listed = listed(set);
        if (listed.isPresent() && set.size() <= 8) {
            return listed.get();
        }
        String known = named.get(set);
        if (known == null) {
            known = "Set " + (named.size() + 1);
            named.put(set, known);
            definitions.put(known, expression(set));
        }
        return "{" + known + "}";
    }

    /** @return the name of the predefined set that is exactly the single character {@code c}, if there is one */
    Optional<String> predefinedChar(char c) {
        return Optional.ofNullable(exact.get(CharSet.ofChar(c)));
    }

    /** @return {@code set} as a sum or difference of terms, the shortest that was found */
    String expression(CharSet set) {
        String additive = additive(set);
        String subtractive = subtractive(set);
        return subtractive != null && subtractive.length() < additive.length() ? subtractive : additive;
    }

    private String additive(CharSet set) {
        List<String> terms = new ArrayList<>();
        CharSet remaining = set;
        List<Predefined> unused = new ArrayList<>(predefined);
        while (!remaining.isEmpty()) {
            Predefined best = null;
            int bestGain = MIN_PREDEFINED_GAIN - 1;
            for (Predefined p : unused) {
                int gain = gain(p.set(), set, remaining);
                if (gain > bestGain) {
                    best = p;
                    bestGain = gain;
                }
            }
            if (best == null) {
                break;
            }
            unused.remove(best);
            terms.add("{" + best.name() + "}");
            remaining = remaining.minus(best.set());
        }
        if (!remaining.isEmpty()) {
            terms.add(literalTerm(remaining));
        }
        return String.join(" + ", terms);
    }

    /** @return how many still-needed characters {@code p} supplies, or 0 if {@code p} has a character that is not wanted */
    private static int gain(CharSet p, CharSet wanted, CharSet remaining) {
        if (!p.minus(wanted).isEmpty()) {
            return 0;
        }
        return p.size() - p.minus(remaining).size();
    }

    /** @return {@code {P} - [missing]} for the smallest predefined {@code P} that holds {@code set}, or {@code null} */
    private String subtractive(CharSet set) {
        Predefined best = null;
        int bestExtra = Integer.MAX_VALUE;
        for (Predefined p : predefined) {
            CharSet extra = p.set().minus(set);
            if (set.minus(p.set()).isEmpty() && !extra.isEmpty() && extra.size() <= MAX_ADJUSTED_CHARS
                    && extra.size() < bestExtra && p.set().size() >= set.size()) {
                best = p;
                bestExtra = extra.size();
            }
        }
        return best == null ? null : "{" + best.name() + "} - " + literalTerm(best.set().minus(set));
    }

    /** @return {@code [abc]} if the set is a few printable characters, otherwise code ranges {@code {#48..#57}} */
    private String literalTerm(CharSet set) {
        return listed(set).filter(t -> set.size() <= MAX_LISTED_CHARS).orElseGet(() -> codes(set));
    }

    private static Optional<String> listed(CharSet set) {
        StringBuilder sb = new StringBuilder("[");
        for (CharSet.Range r : set.ranges()) {
            for (int c = r.lo(); c <= r.hi(); c++) {
                if (c < 0x20 || c > 0x7E) {
                    return Optional.empty();
                }
                if (c == '\'') {
                    sb.append("''");
                } else if (c == ']') {
                    sb.append("']'");
                } else {
                    sb.append((char) c);
                }
            }
        }
        return Optional.of(sb.append(']').toString());
    }

    private static String codes(CharSet set) {
        List<String> items = new ArrayList<>();
        for (CharSet.Range r : set.ranges()) {
            items.add(r.lo() == r.hi() ? "#" + r.lo() : "#" + r.lo() + "..#" + r.hi());
        }
        return "{" + String.join(", ", items) + "}";
    }
}
