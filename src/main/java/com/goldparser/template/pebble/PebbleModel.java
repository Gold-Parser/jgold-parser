package com.goldparser.template.pebble;

import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaState;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import com.goldparser.template.NameWords;
import com.goldparser.template.OutputInfo;
import com.goldparser.template.Padding;
import com.goldparser.template.SymbolGroups;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Builds the data a Pebble template sees. Everything is plain maps and lists, so templates reach it with
 * ordinary {@code a.b} syntax and nothing depends on reflection.
 *
 * <ul>
 *   <li>{@code grammar}: name, version, author, about, caseSensitive, startSymbol, startSymbolName,
 *       initialDfaState, initialLalrState, characterSet, characterMapping, generatedBy, generatedDate</li>
 *   <li>{@code output}: file, fileBase, filePath, path</li>
 *   <li>{@code symbols}: index, name, identifier (the name as GOLD turns it into identifier text: spaces dropped,
 *       punctuation spelled out, e.g. {@code AddExp}, {@code Plus}), idOrdinal (1 for the first symbol with this
 *       identifier ignoring case, 2 for the next, ...), kind (the type code), legacyKind (as kind, but 6 for the start
 *       symbol of a {@code Comment Line} group), kindName, group (index of the group the symbol belongs to, or null),
 *       description, paddedIndex (the index padded on the left to the width of the largest symbol index), paddedGroup
 *       (the same for the group, or null), idPadding (the spaces that bring identifier and ordinal to the length of the
 *       longest one: what {@code ID.Padded} adds to a constant name), terminal, nonTerminal</li>
 *   <li>{@code rules} (also {@code productions}): index, description, head (a symbol), nonterminalIndex,
 *       symbolCount, symbols, terminals (the content terminals of the body), idHead (the head as identifier text,
 *       hyphens dropped), idParts (idHead followed by the identifier text of each content terminal: the raw material
 *       of constant names), idOrdinal and idHeadOrdinal (1 for the first rule with these idParts, or this idHead,
 *       ignoring case; 2 for the next, ...; append them to keep constant names unique), name (the head in angle
 *       brackets, e.g. {@code <Add Exp>}), symbolIndices (the symbol index of each handle symbol), paddedIndex (as for
 *       symbols), idHeadPadding (as idPadding for idHead and idHeadOrdinal), idPaddings (as idPadding for names made
 *       of idParts joined by a separator: a list indexed by the length of the separator, 0 to 8)</li>
 *   <li>{@code charSets}: index, charCount, chars (code points), ranges ({@code lo, hi, count}), rangeParts
 *       (strings such as {@code 48..57}), charsXml</li>
 *   <li>{@code dfaStates}: index, acceptIndex, edgeCount, edges ({@code charSetIndex, target})</li>
 *   <li>{@code lalrStates}: index, actionCount, actions ({@code symbolIndex, action, actionName, value})</li>
 *   <li>{@code groups}: index, name, container, start, end, advance, advanceName, ending, endingName,
 *       nestingCount, nesting (the indexes of the nested groups), nestedGroups ({@code position, index, name} of each
 *       nested group)</li>
 * </ul>
 */
public final class PebbleModel {
    /** Longest {@code ##ID-SEPARATOR} that {@code rule.idPaddings} covers. */
    static final int MAX_SEPARATOR = 8;
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private PebbleModel() { }

    /**
     * @param grammar    the compiled grammar
     * @param outputFile the file being generated
     * @param clock      time source for {@code grammar.generatedDate}
     * @return the template variables
     */
    public static Map<String, Object> create(CompiledGrammar grammar, Path outputFile, Clock clock) {
        List<Map<String, Object>> symbols = new ArrayList<>();
        Map<String, Integer> symbolNames = new HashMap<>();
        for (Symbol s : grammar.symbols()) {
            symbols.add(symbol(grammar, s, symbolNames));
        }
        List<Map<String, Object>> rules = new ArrayList<>();
        Map<List<String>, Integer> ruleNames = new HashMap<>();
        Map<String, Integer> ruleHeads = new HashMap<>();
        for (Production p : grammar.productions()) {
            rules.add(rule(grammar, p, symbols, ruleNames, ruleHeads));
        }
        addIdPadding(symbols, rules);

        Map<String, Object> model = new LinkedHashMap<>();
        model.put("grammar", grammarInfo(grammar, clock));
        model.put("output", output(outputFile));
        model.put("symbols", symbols);
        model.put("rules", rules);
        model.put("productions", rules);
        model.put("charSets", charSets(grammar));
        model.put("dfaStates", dfaStates(grammar));
        model.put("lalrStates", lalrStates(grammar));
        model.put("groups", groups(grammar));
        return model;
    }

    private static Map<String, Object> grammarInfo(CompiledGrammar g, Clock clock) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", g.properties().name());
        m.put("version", g.properties().version());
        m.put("author", g.properties().author());
        m.put("about", g.properties().about());
        m.put("caseSensitive", g.properties().caseSensitive());
        m.put("startSymbol", g.startSymbolIndex());
        m.put("startSymbolName", g.symbol(g.startSymbolIndex()).name());
        m.put("initialDfaState", g.initialDfaState());
        m.put("initialLalrState", g.initialLalrState());
        m.put("characterSet", "Unicode");
        m.put("characterMapping", "Windows-1252");
        m.put("generatedBy", "gold-parser-generator");
        m.put("generatedDate", LocalDateTime.now(clock).format(TIMESTAMP));
        return m;
    }

    private static Map<String, Object> output(Path outputFile) {
        OutputInfo info = OutputInfo.of(outputFile);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("file", info.file());
        m.put("fileBase", info.fileBase());
        m.put("filePath", info.filePath());
        m.put("path", info.path());
        return m;
    }

    /** GOLD pads symbol and rule indexes to the width of the largest symbol index. */
    private static int indexWidth(CompiledGrammar g) {
        return String.valueOf(Math.max(g.symbols().size() - 1, 0)).length();
    }

    /** The text of a constant name that precedes the (constant) prefix: the identifier and its ordinal, if 2 or more. */
    private static String withOrdinal(String text, Object ordinal) {
        return (int) ordinal > 1 ? text + ordinal : text;
    }

    /**
     * Adds what {@code %ID.Padded%} needs: the spaces that bring a constant name to the length of the longest one.
     * A prefix and a separator that is added to every name does not change the differences, so only the part the
     * model knows is measured. Symbols get {@code idPadding}; rules get {@code idHeadPadding} (names made of the head
     * only) and {@code idPaddings} (names made of the idParts), indexed by the length of the separator, which the
     * template chooses, for lengths 0 to {@value #MAX_SEPARATOR}.
     */
    private static void addIdPadding(List<Map<String, Object>> symbols, List<Map<String, Object>> rules) {
        int[] symbolLength = symbols.stream()
                .mapToInt(m -> withOrdinal((String) m.get("identifier"), m.get("idOrdinal")).length()).toArray();
        int[] headLength = rules.stream()
                .mapToInt(m -> withOrdinal((String) m.get("idHead"), m.get("idHeadOrdinal")).length()).toArray();
        for (int i = 0; i < symbols.size(); i++) {
            symbols.get(i).put("idPadding", Padding.padRight("", max(symbolLength) - symbolLength[i]));
        }
        for (int i = 0; i < rules.size(); i++) {
            rules.get(i).put("idHeadPadding", Padding.padRight("", max(headLength) - headLength[i]));
        }
        List<List<Object>> paddings = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) {
            paddings.add(new ArrayList<>());
        }
        for (int separator = 0; separator <= MAX_SEPARATOR; separator++) {
            int[] length = new int[rules.size()];
            for (int i = 0; i < length.length; i++) {
                Map<String, Object> rule = rules.get(i);
                List<?> parts = (List<?>) rule.get("idParts");
                int partsLength = parts.stream().mapToInt(part -> ((String) part).length()).sum();
                length[i] = withOrdinal("x".repeat(partsLength + separator * (parts.size() - 1)),
                        rule.get("idOrdinal")).length();
            }
            for (int i = 0; i < length.length; i++) {
                paddings.get(i).add(Padding.padRight("", max(length) - length[i]));
            }
        }
        for (int i = 0; i < rules.size(); i++) {
            rules.get(i).put("idPaddings", paddings.get(i));
        }
    }

    private static int max(int[] values) {
        return java.util.Arrays.stream(values).max().orElse(0);
    }

    /** Counts how often a name (ignoring letter case) was used so far: 1 for the first, 2 for the next, ... */
    private static <K> int occurrence(Map<K, Integer> seen, K key) {
        return seen.merge(key, 1, Integer::sum);
    }

    private static Map<String, Object> symbol(CompiledGrammar g, Symbol s, Map<String, Integer> names) {
        String identifier = NameWords.identifier(s.name(), false);
        OptionalInt group = SymbolGroups.groupOf(g, s.index());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("index", s.index());
        m.put("name", s.name());
        m.put("identifier", identifier);
        m.put("idOrdinal", occurrence(names, identifier.toLowerCase(Locale.ROOT)));
        m.put("kind", s.kind().code());
        m.put("legacyKind", SymbolGroups.kind(g, s));
        m.put("kindName", s.kind().name());
        m.put("group", group.isPresent() ? (Object) group.getAsInt() : null);
        m.put("paddedIndex", Padding.padLeft(String.valueOf(s.index()), indexWidth(g)));
        m.put("paddedGroup", group.isPresent() ? Padding.padLeft(String.valueOf(group.getAsInt()), indexWidth(g)) : null);
        m.put("description", s.displayName());
        m.put("terminal", s.isTerminalLike());
        m.put("nonTerminal", s.isNonTerminal());
        return m;
    }

    private static Map<String, Object> rule(CompiledGrammar g, Production p, List<Map<String, Object>> symbols,
                                            Map<List<String>, Integer> names, Map<String, Integer> heads) {
        List<Object> body = new ArrayList<>();
        List<Object> terminals = new ArrayList<>();
        String head = NameWords.identifier(g.symbol(p.head()).name(), true);
        List<Object> idParts = new ArrayList<>();
        idParts.add(head);
        for (int index : p.body()) {
            body.add(symbols.get(index));
            if (g.symbol(index).kind() == SymbolKind.TERMINAL) {   // GOLD names rules after content terminals only
                terminals.add(symbols.get(index));
                idParts.add(NameWords.identifier(g.symbol(index).name(), false));
            }
        }
        List<String> key = new ArrayList<>();
        idParts.forEach(part -> key.add(((String) part).toLowerCase(Locale.ROOT)));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("index", p.index());
        m.put("description", g.format(p));
        m.put("head", symbols.get(p.head()));
        m.put("name", "<" + g.symbol(p.head()).name() + ">");
        m.put("paddedIndex", Padding.padLeft(String.valueOf(p.index()), indexWidth(g)));
        m.put("nonterminalIndex", p.head());
        m.put("symbolCount", p.size());
        m.put("symbolIndices", new ArrayList<Object>(p.body()));
        m.put("symbols", body);
        m.put("terminals", terminals);
        m.put("idHead", head);
        m.put("idParts", idParts);
        m.put("idOrdinal", occurrence(names, key));
        m.put("idHeadOrdinal", occurrence(heads, head.toLowerCase(Locale.ROOT)));
        return m;
    }

    private static List<Object> charSets(CompiledGrammar g) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < g.charSets().size(); i++) {
            CharSet cs = g.charSet(i);
            List<Object> chars = new ArrayList<>();
            List<Object> ranges = new ArrayList<>();
            List<Object> parts = new ArrayList<>();
            for (CharSet.Range r : cs.ranges()) {
                int count = r.hi() - r.lo() + 1;
                Map<String, Object> range = new LinkedHashMap<>();
                range.put("lo", r.lo());
                range.put("hi", r.hi());
                range.put("count", count);
                ranges.add(range);
                for (int c = r.lo(); c <= r.hi(); c++) {
                    chars.add(c);
                }
                if (count >= 2) {
                    parts.add(r.lo() + ".." + r.hi());
                } else {
                    for (int c = r.lo(); c <= r.hi(); c++) {
                        parts.add(String.valueOf(c));
                    }
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", i);
            m.put("charCount", cs.size());
            m.put("chars", chars);
            m.put("ranges", ranges);
            m.put("rangeParts", parts);
            m.put("charsXml", com.goldparser.template.Xml.escapeAscii(cs.toRawChars()));
            list.add(m);
        }
        return list;
    }

    private static List<Object> dfaStates(CompiledGrammar g) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < g.dfaStates().size(); i++) {
            DfaState d = g.dfaState(i);
            List<Object> edges = new ArrayList<>();
            d.edges().forEach(e -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("charSetIndex", e.charSetIndex());
                m.put("target", e.target());
                edges.add(m);
            });
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", i);
            m.put("acceptIndex", d.acceptSymbol());
            m.put("edgeCount", d.edges().size());
            m.put("edges", edges);
            list.add(m);
        }
        return list;
    }

    private static List<Object> lalrStates(CompiledGrammar g) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < g.lalrStates().size(); i++) {
            LalrState s = g.lalrState(i);
            List<Object> actions = new ArrayList<>();
            for (LalrAction a : s.actions()) {
                String name = a.type().name();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("symbolIndex", a.symbolId());
                m.put("action", a.type().code());
                m.put("actionName", name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT));
                m.put("value", a.target());
                actions.add(m);
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", i);
            m.put("actionCount", s.actions().size());
            m.put("actions", actions);
            list.add(m);
        }
        return list;
    }

    private static List<Object> groups(CompiledGrammar g) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < g.groups().size(); i++) {
            LexicalGroup gr = g.groups().get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", i);
            m.put("name", gr.name());
            m.put("container", gr.containerSymbol());
            m.put("start", gr.startSymbol());
            m.put("end", gr.endSymbol());
            m.put("advance", gr.advance().ordinal());   // Token = 0, Character = 1
            m.put("advanceName", gr.advance().name());
            m.put("ending", gr.ending().ordinal());     // Open = 0, Closed = 1
            m.put("endingName", gr.ending().name());
            m.put("nestingCount", gr.nesting().size());
            m.put("nesting", new ArrayList<Object>(gr.nesting()));
            List<Object> nested = new ArrayList<>();
            for (int position = 0; position < gr.nesting().size(); position++) {
                int groupIndex = gr.nesting().get(position);
                Map<String, Object> n = new LinkedHashMap<>();
                n.put("position", position);
                n.put("index", groupIndex);
                n.put("name", g.groups().get(groupIndex).name());
                nested.add(n);
            }
            m.put("nestedGroups", nested);
            list.add(m);
        }
        return list;
    }
}
