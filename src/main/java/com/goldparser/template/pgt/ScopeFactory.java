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
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Knows which variables each block type exposes and how to compute them from a {@link CompiledGrammar}. This
 * is the only class that maps template blocks to grammar data. All variable names below are normalized
 * (lower case, no hyphens).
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

    // ----- blocks that render once --------------------------------------------------------------------

    /** @return the scope of a non-loop block (parameters or a table header) */
    Scope blockScope(BlockKind kind, Scope parent, RenderSettings settings) {
        Map<String, String> v = new HashMap<>();
        switch (kind) {
            case PARAMETERS:
                parameters(v, settings);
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
        OutputInfo out = OutputInfo.of(outputFile);
        v.put("outputfile", out.file());
        v.put("outputfilebase", out.fileBase());
        v.put("outputfilepath", out.filePath());
        v.put("outputpath", out.path());
    }

    // ----- loop blocks: one scope per item ------------------------------------------------------------

    /** @return one scope per item of a loop block, in table order */
    List<Scope> itemScopes(BlockKind kind, Scope parent, RenderSettings settings) {
        switch (kind) {
            case SYMBOLS: return symbols(parent, settings);
            case RULES: return rules(parent, settings);
            case RULE_SYMBOLS: return ruleSymbols(parent, settings);
            case CHAR_SETS: return charSets(parent, settings);
            case CHARS: return chars(parent, settings);
            case DFA_STATES: return dfaStates(parent, settings);
            case DFA_EDGES: return dfaEdges(parent, settings);
            case LALR_STATES: return lalrStates(parent, settings);
            case LALR_ACTIONS: return lalrActions(parent, settings);
            case GROUPS: return groups(parent, settings);
            case NESTED_GROUPS: return nestedGroups(parent, settings);
            default: throw new IllegalArgumentException(kind + " is not a loop block");
        }
    }

    private List<Scope> symbols(Scope parent, RenderSettings s) {
        List<String> ids = new IdentifierGenerator(s).symbolIds(grammar);
        return loop(parent, s, grammar.symbols(), (Symbol sym, Map<String, String> v) -> {
            v.put("index", String.valueOf(sym.index()));
            v.put("value", String.valueOf(sym.index()));
            v.put("name", sym.name());
            v.put("id", ids.get(sym.index()));
            v.put("kind", String.valueOf(SymbolGroups.kind(grammar, sym)));   // 6 for a "Comment Line" start symbol
            v.put("type", String.valueOf(sym.kind().code()));
            v.put("group", SymbolGroups.groupOf(grammar, sym.index()).isPresent()
                    ? String.valueOf(SymbolGroups.groupOf(grammar, sym.index()).getAsInt()) : s.unsetValue());
            v.put("description", sym.displayName());
        });
    }

    private List<Scope> rules(Scope parent, RenderSettings s) {
        List<String> ids = new IdentifierGenerator(s).ruleIds(grammar);
        return loop(parent, s, grammar.productions(), (Production p, Map<String, String> v) -> {
            v.put("index", String.valueOf(p.index()));
            v.put("value", String.valueOf(p.index()));
            v.put("id", ids.get(p.index()));
            v.put("description", grammar.format(p));
            v.put("nonterminalindex", String.valueOf(p.head()));
            v.put("symbolcount", String.valueOf(p.size()));
        });
    }

    private List<Scope> ruleSymbols(Scope parent, RenderSettings s) {
        Production p = require(parent, Production.class, "RULE-SYMBOLS");
        return loop(parent, s, p.body(), (Integer symbol, Map<String, String> v) ->
                v.put("symbolindex", String.valueOf(symbol)));
    }

    private List<Scope> charSets(Scope parent, RenderSettings s) {
        List<CharSet> sets = grammar.charSets();
        return loop(parent, s, sets, (CharSet cs, Map<String, String> v) -> {
            v.put("index", String.valueOf(sets.indexOf(cs)));
            v.put("charcount", String.valueOf(cs.size()));
            v.put("chars.list", charList(cs, s));
            v.put("chars.rangelist", rangeList(cs, s));
            v.put("chars.xml", Xml.escapeAscii(cs.toRawChars()));
        });
    }

    private List<Scope> chars(Scope parent, RenderSettings s) {
        CharSet cs = require(parent, CharSet.class, "CHARS");
        List<Integer> codes = new ArrayList<>();
        for (CharSet.Range r : cs.ranges()) {
            for (int c = r.lo(); c <= r.hi(); c++) {
                codes.add(c);
            }
        }
        return loop(parent, s, codes, (Integer code, Map<String, String> v) ->
                v.put("unicodeindex", String.valueOf(code)));
    }

    private List<Scope> dfaStates(Scope parent, RenderSettings s) {
        List<DfaState> states = grammar.dfaStates();
        int[] next = {0};
        return loop(parent, s, states, (DfaState d, Map<String, String> v) -> {
            v.put("index", String.valueOf(next[0]++));
            v.put("acceptindex", String.valueOf(d.acceptSymbol()));
            v.put("edgecount", String.valueOf(d.edges().size()));
        });
    }

    private List<Scope> dfaEdges(Scope parent, RenderSettings s) {
        DfaState d = require(parent, DfaState.class, "DFA-EDGES");
        return loop(parent, s, d.edges(), (DfaEdge e, Map<String, String> v) -> {
            v.put("charsetindex", String.valueOf(e.charSetIndex()));
            v.put("target", String.valueOf(e.target()));
        });
    }

    private List<Scope> lalrStates(Scope parent, RenderSettings s) {
        int[] next = {0};
        return loop(parent, s, grammar.lalrStates(), (LalrState l, Map<String, String> v) -> {
            v.put("index", String.valueOf(next[0]++));
            v.put("actioncount", String.valueOf(l.actions().size()));
        });
    }

    private List<Scope> lalrActions(Scope parent, RenderSettings s) {
        LalrState l = require(parent, LalrState.class, "LALR-ACTIONS");
        return loop(parent, s, l.actions(), (LalrAction a, Map<String, String> v) -> {
            v.put("symbolindex", String.valueOf(a.symbolId()));
            v.put("action", String.valueOf(a.type().code()));
            v.put("action.name", capitalized(a.type().name()));
            v.put("value", String.valueOf(a.target()));
        });
    }

    private List<Scope> groups(Scope parent, RenderSettings s) {
        List<LexicalGroup> groups = grammar.groups();
        return loop(parent, s, groups, (LexicalGroup g, Map<String, String> v) -> {
            v.put("index", String.valueOf(groups.indexOf(g)));
            v.put("name", g.name());
            v.put("container", String.valueOf(g.containerSymbol()));
            v.put("start", String.valueOf(g.startSymbol()));
            v.put("end", String.valueOf(g.endSymbol()));
            v.put("advance", String.valueOf(g.advance().ordinal()));   // Token = 0, Character = 1
            v.put("ending", String.valueOf(g.ending().ordinal()));     // Open = 0, Closed = 1
            v.put("nestingcount", String.valueOf(g.nesting().size()));
        });
    }

    private List<Scope> nestedGroups(Scope parent, RenderSettings s) {
        LexicalGroup g = require(parent, LexicalGroup.class, "NESTED-GROUPS");
        return loop(parent, s, g.nesting(), (Integer index, Map<String, String> v) ->
                v.put("index", String.valueOf(index)));
    }

    // ----- helpers --------------------------------------------------------------------------------------

    /**
     * Builds one scope per item: fills the variables, adds {@code %Delimiter%} (the delimiter for every item but
     * the last, blanks for the last) and records the longest value of each variable for {@code .Padded}.
     */
    private static <T> List<Scope> loop(Scope parent, RenderSettings settings, List<T> items,
                                        BiConsumer<T, Map<String, String>> filler) {
        List<Map<String, String>> rows = new ArrayList<>();
        Map<String, Integer> widths = new HashMap<>();
        for (T item : items) {
            Map<String, String> row = new HashMap<>();
            filler.accept(item, row);
            row.forEach((key, value) -> widths.merge(key, value.length(), Math::max));
            rows.add(row);
        }
        String blank = " ".repeat(settings.delimiter().length());
        List<Scope> scopes = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).put("delimiter", i < rows.size() - 1 ? settings.delimiter() : blank);
            scopes.add(parent.child(rows.get(i), widths, items.get(i)));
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

    private static String capitalized(String enumName) {
        return enumName.charAt(0) + enumName.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    private static String listSeparator(RenderSettings s) {
        return (s.delimiter().isEmpty() ? "," : s.delimiter()) + " ";
    }

    private static String charList(CharSet cs, RenderSettings s) {
        List<String> codes = new ArrayList<>();
        for (CharSet.Range r : cs.ranges()) {
            for (int c = r.lo(); c <= r.hi(); c++) {
                codes.add(String.valueOf(c));
            }
        }
        return String.join(listSeparator(s), codes);
    }

    /** Runs of three or more consecutive characters are written as {@code lo..hi}. */
    private static String rangeList(CharSet cs, RenderSettings s) {
        List<String> parts = new ArrayList<>();
        for (CharSet.Range r : cs.ranges()) {
            int length = r.hi() - r.lo() + 1;
            if (length >= 3) {
                parts.add(r.lo() + s.rangeChars() + r.hi());
            } else {
                for (int c = r.lo(); c <= r.hi(); c++) {
                    parts.add(String.valueOf(c));
                }
            }
        }
        return String.join(listSeparator(s), parts);
    }
}
