package com.goldparser.io;

import com.goldparser.model.AdvanceMode;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaState;
import com.goldparser.model.EndingMode;
import com.goldparser.model.GrammarProperties;
import com.goldparser.model.LalrAction;
import com.goldparser.model.LalrActionType;
import com.goldparser.model.LalrState;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Lossless, human-readable JSON representation of a {@link CompiledGrammar} (UTF-8). Unlike CGT v1.0 it keeps
 * every group attribute and has no 16-bit limits.
 */
public final class JsonSerializationStrategy implements SerializationStrategy {
    private static final String FORMAT = "goldparser-compiled-grammar";

    @Override public String formatName() { return "json"; }
    @Override public String fileExtension() { return "json"; }

    private static String ints(List<Integer> l) {
        return l.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    @Override
    public void write(CompiledGrammar g, OutputStream out) throws IOException {
        StringBuilder sb = new StringBuilder("{\n");
        GrammarProperties p = g.properties();
        sb.append("  \"format\": ").append(MiniJson.quote(FORMAT)).append(",\n  \"version\": 1,\n");
        sb.append("  \"properties\": {\"name\": ").append(MiniJson.quote(p.name()))
                .append(", \"version\": ").append(MiniJson.quote(p.version()))
                .append(", \"author\": ").append(MiniJson.quote(p.author()))
                .append(", \"about\": ").append(MiniJson.quote(p.about()))
                .append(", \"caseSensitive\": ").append(p.caseSensitive()).append("},\n");
        sb.append("  \"startSymbol\": ").append(g.startSymbolIndex()).append(",\n");
        sb.append("  \"initialDfaState\": ").append(g.initialDfaState()).append(",\n");
        sb.append("  \"initialLalrState\": ").append(g.initialLalrState()).append(",\n");

        sb.append("  \"symbols\": [\n").append(g.symbols().stream()
                .map(s -> "    {\"name\": " + MiniJson.quote(s.name()) + ", \"kind\": \"" + s.kind().name() + "\"}")
                .collect(Collectors.joining(",\n"))).append("\n  ],\n");

        sb.append("  \"charSets\": [\n").append(g.charSets().stream()
                .map(cs -> "    [" + cs.ranges().stream().map(r -> "[" + r.lo() + "," + r.hi() + "]")
                        .collect(Collectors.joining(",")) + "]")
                .collect(Collectors.joining(",\n"))).append("\n  ],\n");

        sb.append("  \"productions\": [\n").append(g.productions().stream()
                .map(pr -> "    {\"head\": " + pr.head() + ", \"body\": [" + ints(pr.body()) + "]}")
                .collect(Collectors.joining(",\n"))).append("\n  ],\n");

        sb.append("  \"dfa\": [\n").append(g.dfaStates().stream()
                .map(d -> "    {\"accept\": " + d.acceptSymbol() + ", \"edges\": ["
                        + d.edges().stream().map(e -> "[" + e.charSetIndex() + "," + e.target() + "]")
                        .collect(Collectors.joining(",")) + "]}")
                .collect(Collectors.joining(",\n"))).append("\n  ],\n");

        sb.append("  \"lalr\": [\n").append(g.lalrStates().stream()
                .map(l -> "    [" + l.actions().stream()
                        .map(a -> "[" + a.symbolId() + ",\"" + a.type().name() + "\"," + a.target() + "]")
                        .collect(Collectors.joining(",")) + "]")
                .collect(Collectors.joining(",\n"))).append("\n  ],\n");

        sb.append("  \"groups\": [").append(g.groups().stream()
                .map(gr -> "\n    {\"name\": " + MiniJson.quote(gr.name()) + ", \"container\": " + gr.containerSymbol()
                        + ", \"start\": " + gr.startSymbol() + ", \"end\": " + gr.endSymbol()
                        + ", \"advance\": \"" + gr.advance() + "\", \"ending\": \"" + gr.ending()
                        + "\", \"nesting\": [" + ints(gr.nesting()) + "]}")
                .collect(Collectors.joining(","))).append(g.groups().isEmpty() ? "" : "\n  ").append("]\n}\n");
        out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object o) {
        return (List<Object>) o;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private static int num(Object o) {
        return ((Long) o).intValue();
    }

    @Override
    public CompiledGrammar read(InputStream in) throws IOException {
        Object root = MiniJson.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        try {
            Map<String, Object> m = map(root);
            if (!FORMAT.equals(m.get("format"))) {
                throw new IOException("Not a " + FORMAT + " document");
            }
            Map<String, Object> pm = map(m.get("properties"));
            GrammarProperties props = new GrammarProperties((String) pm.get("name"), (String) pm.get("version"),
                    (String) pm.get("author"), (String) pm.get("about"), (Boolean) pm.get("caseSensitive"));

            List<Symbol> symbols = new ArrayList<>();
            for (Object o : list(m.get("symbols"))) {
                Map<String, Object> s = map(o);
                symbols.add(Symbol.create(symbols.size(), (String) s.get("name"),
                        SymbolKind.valueOf((String) s.get("kind"))));
            }
            List<CharSet> sets = new ArrayList<>();
            for (Object o : list(m.get("charSets"))) {
                List<CharSet.Range> ranges = new ArrayList<>();
                for (Object r : list(o)) {
                    ranges.add(new CharSet.Range(num(list(r).get(0)), num(list(r).get(1))));
                }
                sets.add(new CharSet(ranges));
            }
            List<Production> prods = new ArrayList<>();
            for (Object o : list(m.get("productions"))) {
                Map<String, Object> pr = map(o);
                List<Integer> body = new ArrayList<>();
                list(pr.get("body")).forEach(b -> body.add(num(b)));
                prods.add(new Production(prods.size(), num(pr.get("head")), body));
            }
            List<DfaState> dfa = new ArrayList<>();
            for (Object o : list(m.get("dfa"))) {
                Map<String, Object> d = map(o);
                DfaState.Builder b = DfaState.builder();
                if (num(d.get("accept")) >= 0) {
                    b.accept(num(d.get("accept")));
                }
                for (Object e : list(d.get("edges"))) {
                    b.edge(num(list(e).get(0)), num(list(e).get(1)));
                }
                dfa.add(b.build());
            }
            List<LalrState> lalr = new ArrayList<>();
            for (Object o : list(m.get("lalr"))) {
                List<LalrAction> actions = new ArrayList<>();
                for (Object a : list(o)) {
                    List<Object> t = list(a);
                    actions.add(LalrAction.of(LalrActionType.valueOf((String) t.get(1)), num(t.get(0)), num(t.get(2))));
                }
                lalr.add(new LalrState(actions));
            }
            List<LexicalGroup> groups = new ArrayList<>();
            for (Object o : list(m.get("groups"))) {
                Map<String, Object> gr = map(o);
                List<Integer> nesting = new ArrayList<>();
                list(gr.get("nesting")).forEach(n -> nesting.add(num(n)));
                groups.add(new LexicalGroup((String) gr.get("name"), num(gr.get("container")), num(gr.get("start")),
                        num(gr.get("end")), AdvanceMode.valueOf((String) gr.get("advance")),
                        EndingMode.valueOf((String) gr.get("ending")), nesting));
            }
            return CompiledGrammar.builder().properties(props).symbols(symbols).charSets(sets).productions(prods)
                    .dfaStates(dfa).lalrStates(lalr).groups(groups).startSymbol(num(m.get("startSymbol")))
                    .initialDfaState(num(m.get("initialDfaState"))).initialLalrState(num(m.get("initialLalrState")))
                    .build();
        } catch (ClassCastException | NullPointerException | IllegalArgumentException e) {
            throw new IOException("Malformed grammar JSON: " + e.getMessage(), e);
        }
    }
}
