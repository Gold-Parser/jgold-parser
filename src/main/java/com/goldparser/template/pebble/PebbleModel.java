package com.goldparser.template.pebble;

import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaState;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.template.OutputInfo;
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

/**
 * Builds the data a Pebble template sees. Everything is plain maps and lists, so templates reach it with
 * ordinary {@code a.b} syntax and nothing depends on reflection.
 *
 * <ul>
 *   <li>{@code grammar}: name, version, author, about, caseSensitive, startSymbol, startSymbolName,
 *       initialDfaState, initialLalrState, characterSet, characterMapping, generatedBy, generatedDate</li>
 *   <li>{@code output}: file, fileBase, filePath, path</li>
 *   <li>{@code symbols}: index, name, kind, kindName, description, terminal, nonTerminal</li>
 *   <li>{@code rules} (also {@code productions}): index, description, head (a symbol), nonterminalIndex,
 *       symbolCount, symbols, terminals (the terminal symbols of the body), idParts (head name followed by the
 *       terminal names, the raw material of constant names), idOrdinal (1 for the first rule with these
 *       idParts, 2 for the next, ...; use it to keep constant names unique)</li>
 *   <li>{@code charSets}: index, charCount, chars (code points), ranges ({@code lo, hi, count}), rangeParts
 *       (strings such as {@code 48..57}), charsXml</li>
 *   <li>{@code dfaStates}: index, acceptIndex, edgeCount, edges ({@code charSetIndex, target})</li>
 *   <li>{@code lalrStates}: index, actionCount, actions ({@code symbolIndex, action, actionName, value})</li>
 *   <li>{@code groups}: index, name, container, start, end, advance, advanceName, ending, endingName,
 *       nestingCount, nesting</li>
 * </ul>
 */
public final class PebbleModel {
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
        for (Symbol s : grammar.symbols()) {
            symbols.add(symbol(s));
        }
        List<Map<String, Object>> rules = new ArrayList<>();
        Map<List<Object>, Integer> occurrences = new HashMap<>();
        for (Production p : grammar.productions()) {
            Map<String, Object> rule = rule(grammar, p, symbols);
            @SuppressWarnings("unchecked")
            List<Object> parts = (List<Object>) rule.get("idParts");
            rule.put("idOrdinal", occurrences.merge(parts, 1, Integer::sum));
            rules.add(rule);
        }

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

    private static Map<String, Object> symbol(Symbol s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("index", s.index());
        m.put("name", s.name());
        m.put("kind", s.kind().code());
        m.put("kindName", s.kind().name());
        m.put("description", s.displayName());
        m.put("terminal", s.isTerminalLike());
        m.put("nonTerminal", s.isNonTerminal());
        return m;
    }

    private static Map<String, Object> rule(CompiledGrammar g, Production p, List<Map<String, Object>> symbols) {
        List<Object> body = new ArrayList<>();
        List<Object> terminals = new ArrayList<>();
        List<Object> idParts = new ArrayList<>();
        idParts.add(g.symbol(p.head()).name());
        for (int index : p.body()) {
            body.add(symbols.get(index));
            if (g.symbol(index).isTerminalLike()) {
                terminals.add(symbols.get(index));
                idParts.add(g.symbol(index).name());
            }
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("index", p.index());
        m.put("description", g.format(p));
        m.put("head", symbols.get(p.head()));
        m.put("nonterminalIndex", p.head());
        m.put("symbolCount", p.size());
        m.put("symbols", body);
        m.put("terminals", terminals);
        m.put("idParts", idParts);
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
                if (count >= 3) {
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
            list.add(m);
        }
        return list;
    }
}
