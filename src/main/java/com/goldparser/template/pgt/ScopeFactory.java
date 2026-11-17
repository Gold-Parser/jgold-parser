package com.goldparser.template.pgt;

import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import com.goldparser.model.GrammarProperties;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrState;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.template.OutputInfo;
import com.goldparser.template.SymbolGroups;
import com.goldparser.template.Xml;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Knows which variables each block type exposes and how to compute them from a {@link CompiledGrammar}. This is the
 * only class that maps template blocks to grammar data. All variable names below are normalized (lower case, no
 * hyphens), so {@code Char-Set-Index} is {@code charsetindex}.
 *
 * <p>Most values are fixed when a loop starts (constant names, padding). Those that depend on a setting a template may
 * change inside the loop (the delimiter and everything built with it, the text for "no value") are computed each time
 * they are read, from the {@link RenderState}.
 */
final class ScopeFactory {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CompiledGrammar grammar;
    private final Path outputFile;
    private final Clock clock;

    ScopeFactory(CompiledGrammar grammar, Path outputFile, Clock clock) {
        this.grammar = grammar;
        this.outputFile = outputFile.toAbsolutePath();
        this.clock = clock;
    }

    /** The variables of one table item: fixed values plus values computed when read. */
    private static final class Row {
        final Map<String, String> values = new HashMap<>();
        final Map<String, Supplier<String>> dynamic = new HashMap<>();

        void put(String key, String value) {
            values.put(key, value);
        }

        void dyn(String key, Supplier<String> supplier) {
            dynamic.put(key, supplier);
        }
    }

    // ----- global variables ---------------------------------------------------------------------------

    /** @return the outermost scope, holding the output file variables (visible everywhere, as in GOLD) */
    Scope root() {
        OutputInfo out = OutputInfo.of(outputFile);
        Map<String, String> v = new HashMap<>();
        v.put("outputfile", out.file());
        v.put("outputfilebase", out.fileBase());
        v.put("outputfilepath", out.filePath());
        v.put("outputpath", out.path());
        return Scope.root(v);
    }

    // ----- blocks that render once --------------------------------------------------------------------

    /** @return the scope of a non-loop block (parameters or a table header) */
    Scope blockScope(BlockKind kind, Scope parent, RenderState state) {
        Map<String, String> v = new HashMap<>();
        switch (kind) {
            case PARAMETERS:
                parameters(v, state.settings());
                break;
            case SYMBOL_TABLE:
                v.put("count", String.valueOf(grammar.symbols().size()));
                break;
            case RULE_TABLE:
                v.put("count", String.valueOf(grammar.productions().size()));
                break;
            case CHAR_SET_TABLE:
                v.put("count", String.valueOf(grammar.charSets().size()));
                break;
            case DFA_TABLE:
                v.put("count", String.valueOf(grammar.dfaStates().size()));
                v.put("initialstate", String.valueOf(grammar.initialDfaState()));
                break;
            case LALR_TABLE:
                v.put("count", String.valueOf(grammar.lalrStates().size()));
                v.put("initialstate", String.valueOf(grammar.initialLalrState()));
                break;
            case GROUP_TABLE:
                v.put("count", String.valueOf(grammar.groups().size()));
                break;
            default:
                throw new IllegalArgumentException(kind + " is a loop block");
        }
        return parent.child(v, Map.of(), null);
    }

    private void parameters(Map<String, String> v, RenderSettings settings) {
        GrammarProperties p = grammar.properties();
        v.put("name", p.name());
        v.put("version", p.version());
        v.put("author", p.author());
        v.put("about", p.about());
        v.put("casesensitive", settings.bool(p.caseSensitive()));
        v.put("startsymbol", String.valueOf(grammar.startSymbolIndex()));
        v.put("characterset", "Unicode");
        v.put("charactermapping", "Windows-1252");
        v.put("generatedby", "gold-parser-generator");
        v.put("generateddate", LocalDateTime.now(clock).format(TIMESTAMP));
    }

    // ----- loop blocks: one scope per item ------------------------------------------------------------

    /** @return one scope per item of a loop block, in table order */
    List<Scope> itemScopes(BlockKind kind, Scope parent, RenderState state) {
        switch (kind) {
            case SYMBOLS: return symbols(parent, state);
            case RULES: return rules(parent, state);
            case RULE_SYMBOLS: return ruleSymbols(parent, state);
            case CHAR_SETS: return charSets(parent, state);
            case CHARS: return chars(parent, state);
            case DFA_STATES: return dfaStates(parent, state);
            case DFA_EDGES: return dfaEdges(parent, state);
            case LALR_STATES: return lalrStates(parent, state);
            case LALR_ACTIONS: return lalrActions(parent, state);
            case GROUPS: return groups(parent, state);
            case NESTED_GROUPS: return nestedGroups(parent, state);
            default: throw new IllegalArgumentException(kind + " is not a loop block");
        }
    }

    /** Width of the largest symbol index; GOLD pads {@code Value.Padded} of symbols and of rules to it. */
    private int indexWidth() {
        return String.valueOf(Math.max(grammar.symbols().size() - 1, 0)).length();
    }

    private List<Scope> symbols(Scope parent, RenderState state) {
        List<String> ids = new IdentifierGenerator(state.settings()).symbolIds(grammar);
        int idWidth = ids.stream().mapToInt(String::length).max().orElse(0);
        int width = indexWidth();
        return loop(parent, state, grammar.symbols(), (Symbol sym, Row r) -> {
            String id = ids.get(sym.index());
            OptionalInt group = SymbolGroups.groupOf(grammar, sym.index());
            r.put("index", String.valueOf(sym.index()));
            r.put("value", String.valueOf(sym.index()));
            r.put("value.padded", padLeft(String.valueOf(sym.index()), width));
            r.put("name", sym.name());
            r.put("id", id);
            r.put("id.padded", padRight(id, idWidth));
            r.put("kind", String.valueOf(SymbolGroups.kind(grammar, sym)));   // 6 for a "Comment Line" start symbol
            r.put("type", String.valueOf(sym.kind().code()));
            r.dyn("group", () -> group.isPresent() ? String.valueOf(group.getAsInt()) : state.settings().unsetValue());
            r.dyn("group.padded", () -> group.isPresent()
                    ? padLeft(String.valueOf(group.getAsInt()), width) : state.settings().unsetValue());
            r.put("description", sym.displayName());
        });
    }

    private List<Scope> rules(Scope parent, RenderState state) {
        List<String> ids = new IdentifierGenerator(state.settings()).ruleIds(grammar);
        int idWidth = ids.stream().mapToInt(String::length).max().orElse(0);
        int width = indexWidth();   // as in GOLD, rules are padded to the width of the largest *symbol* index
        return loop(parent, state, grammar.productions(), (Production p, Row r) -> {
            String id = ids.get(p.index());
            r.put("index", String.valueOf(p.index()));
            r.put("value", String.valueOf(p.index()));
            r.put("value.padded", padLeft(String.valueOf(p.index()), width));
            r.put("id", id);
            r.put("id.padded", padRight(id, idWidth));
            r.put("description", grammar.format(p));
            r.put("name", "<" + grammar.symbol(p.head()).name() + ">");
            r.put("nonterminalindex", String.valueOf(p.head()));
            r.put("symbolcount", String.valueOf(p.size()));
            r.dyn("symbollist", () -> join(p.body(), state.settings().delimiter()));
        });
    }

    private List<Scope> ruleSymbols(Scope parent, RenderState state) {
        Production p = require(parent, Production.class, "RULE-SYMBOLS");
        return loop(parent, state, p.body(), (Integer symbol, Row r) -> r.put("symbolindex", String.valueOf(symbol)));
    }

    private List<Scope> charSets(Scope parent, RenderState state) {
        List<CharSet> sets = grammar.charSets();
        int[] next = {0};
        return loop(parent, state, sets, (CharSet cs, Row r) -> {
            r.put("index", String.valueOf(next[0]++));
            r.put("charcount", String.valueOf(cs.size()));
            r.put("chars.xml", Xml.escapeAscii(cs.toRawChars()));
            r.dyn("chars.list", () -> join(codes(cs), state.settings().delimiter()));
            r.dyn("chars.rangelist", () -> rangeList(cs, state.settings()));
        });
    }

    private List<Scope> chars(Scope parent, RenderState state) {
        CharSet cs = require(parent, CharSet.class, "CHARS");
        return loop(parent, state, codes(cs), (Integer code, Row r) -> r.put("unicodeindex", String.valueOf(code)));
    }

    private List<Scope> dfaStates(Scope parent, RenderState state) {
        int[] next = {0};
        return loop(parent, state, grammar.dfaStates(), (DfaState d, Row r) -> {
            r.put("index", String.valueOf(next[0]++));
            r.put("acceptindex", String.valueOf(d.acceptSymbol()));
            r.put("edgecount", String.valueOf(d.edges().size()));
        });
    }

    private List<Scope> dfaEdges(Scope parent, RenderState state) {
        DfaState d = require(parent, DfaState.class, "DFA-EDGES");
        return loop(parent, state, d.edges(), (DfaEdge e, Row r) -> {
            r.put("charsetindex", String.valueOf(e.charSetIndex()));
            r.put("target", String.valueOf(e.target()));
        });
    }

    private List<Scope> lalrStates(Scope parent, RenderState state) {
        int[] next = {0};
        return loop(parent, state, grammar.lalrStates(), (LalrState l, Row r) -> {
            r.put("index", String.valueOf(next[0]++));
            r.put("actioncount", String.valueOf(l.actions().size()));
        });
    }

    private List<Scope> lalrActions(Scope parent, RenderState state) {
        LalrState l = require(parent, LalrState.class, "LALR-ACTIONS");
        return loop(parent, state, l.actions(), (LalrAction a, Row r) -> {
            String name = a.type().name().charAt(0) + a.type().name().substring(1).toLowerCase(Locale.ROOT);
            r.put("symbolindex", String.valueOf(a.symbolId()));
            r.put("action", String.valueOf(a.type().code()));
            r.put("action.name", name);   // the older spelling; Action-Name is the same as actionname
            r.put("actionname", name);
            r.put("value", String.valueOf(a.target()));
        });
    }

    private List<Scope> groups(Scope parent, RenderState state) {
        List<LexicalGroup> groups = grammar.groups();
        int[] next = {0};
        return loop(parent, state, groups, (LexicalGroup g, Row r) -> {
            r.put("index", String.valueOf(next[0]++));
            r.put("name", g.name());
            r.put("container", String.valueOf(g.containerSymbol()));
            r.put("start", String.valueOf(g.startSymbol()));
            r.put("end", String.valueOf(g.endSymbol()));
            r.put("advance", String.valueOf(g.advance().ordinal()));   // Token = 0, Character = 1
            r.put("ending", String.valueOf(g.ending().ordinal()));     // Open = 0, Closed = 1
            r.put("nestingcount", String.valueOf(g.nesting().size()));
            r.dyn("nestinglist", () -> join(g.nesting(), state.settings().delimiter()));
        });
    }

    private List<Scope> nestedGroups(Scope parent, RenderState state) {
        LexicalGroup g = require(parent, LexicalGroup.class, "NESTED-GROUPS");
        int[] position = {0};
        return loop(parent, state, g.nesting(), (Integer groupIndex, Row r) -> {
            r.put("nestedindex", String.valueOf(position[0]++));          // the position in the nesting list, as in GOLD
            r.put("nestedname", grammar.groups().get(groupIndex).name());
            r.put("index", String.valueOf(groupIndex));                    // the nested group's own index (XML.pgt uses it)
        });
    }

    // ----- helpers --------------------------------------------------------------------------------------

    /**
     * Builds one scope per item: fills the variables and adds {@code %Delimiter%}, which is read when used: the
     * delimiter in effect for every item but the last, blanks of the same length for the last.
     */
    private static <T> List<Scope> loop(Scope parent, RenderState state, List<T> items, BiConsumer<T, Row> filler) {
        List<Scope> scopes = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Row row = new Row();
            filler.accept(items.get(i), row);
            boolean last = i == items.size() - 1;
            row.dyn("delimiter", () -> {
                String d = state.settings().delimiter();
                return last ? " ".repeat(d.length()) : d;
            });
            scopes.add(parent.child(row.values, row.dynamic, items.get(i)));
        }
        return scopes;
    }

    private static <T> T require(Scope scope, Class<T> type, String block) {
        T subject = scope.subject(type);
        if (subject == null) {
            throw new IllegalStateException("##" + block + " has no enclosing block providing a "
                    + type.getSimpleName());
        }
        return type.cast(subject);
    }

    private static String padLeft(String text, int width) {
        return " ".repeat(Math.max(0, width - text.length())) + text;
    }

    private static String padRight(String text, int width) {
        return text + " ".repeat(Math.max(0, width - text.length()));
    }

    private static String join(List<Integer> numbers, String separator) {
        return numbers.stream().map(String::valueOf).collect(Collectors.joining(separator));
    }

    private static List<Integer> codes(CharSet cs) {
        List<Integer> codes = new ArrayList<>();
        for (CharSet.Range r : cs.ranges()) {
            for (int c = r.lo(); c <= r.hi(); c++) {
                codes.add(c);
            }
        }
        return codes;
    }

    /** A run of two or more consecutive characters is written {@code first..last}; a lone one as itself. */
    private static String rangeList(CharSet cs, RenderSettings s) {
        List<String> parts = new ArrayList<>();
        for (CharSet.Range r : cs.ranges()) {
            parts.add(r.lo() == r.hi() ? String.valueOf(r.lo()) : r.lo() + s.rangeChars() + r.hi());
        }
        return String.join(s.delimiter(), parts);
    }
}
