package com.goldparser.io;

import com.goldparser.model.AdvanceMode;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * GOLD "Compiled Grammar Table" v1.0 binary format (little-endian, UTF-16LE strings, typed multi-value records),
 * identical on the wire to the CGT layout of the reference sources.
 *
 * <p>CGT v1.0 has no notion of group attributes: groups are stored as group start / end symbols and rebuilt on
 * load from the {@code X Start}, {@code X End}, {@code X Line} naming convention with default attributes. Use
 * {@link JsonSerializationStrategy} for a lossless round trip of exotic groups.
 */
public final class CgtSerializationStrategy implements SerializationStrategy {
    private static final String HEADER = "GOLD Parser Tables/v1.0";
    private static final Object EMPTY = GoldRecords.EMPTY;

    @Override public String formatName() { return "cgt"; }
    @Override public String fileExtension() { return "cgt"; }

    // ---------------------------------------------------------------------------------------------- write

    private static void write(ByteArrayOutputStream out, char type, List<Object> values) {
        GoldRecords.write(out, type, values, false);   // CGT integers are signed 16-bit
    }

    @Override
    public void write(CompiledGrammar g, OutputStream out) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        GoldRecords.writeString(buf, HEADER);
        GrammarProperties p = g.properties();
        write(buf, 'P', List.of(p.name(), p.version(), p.author(), p.about(), p.caseSensitive(), g.startSymbolIndex()));
        write(buf, 'T', List.of(g.symbols().size(), g.charSets().size(), g.productions().size(),
                g.dfaStates().size(), g.lalrStates().size()));
        write(buf, 'I', List.of(g.initialDfaState(), g.initialLalrState()));
        for (int i = 0; i < g.charSets().size(); i++) {
            write(buf, 'C', List.of(i, g.charSet(i).toRawChars()));
        }
        for (Symbol s : g.symbols()) {
            write(buf, 'S', List.of(s.index(), s.name(), s.kind().code()));
        }
        for (Production pr : g.productions()) {
            List<Object> v = new ArrayList<>(List.of(pr.index(), pr.head(), EMPTY));
            v.addAll(pr.body());
            write(buf, 'R', v);
        }
        for (int i = 0; i < g.dfaStates().size(); i++) {
            DfaState d = g.dfaState(i);
            List<Object> v = new ArrayList<>(List.of(i, d.accepting(), Math.max(d.acceptSymbol(), 0), EMPTY));
            for (DfaEdge e : d.edges()) {
                v.add(e.charSetIndex());
                v.add(e.target());
                v.add(EMPTY);
            }
            write(buf, 'D', v);
        }
        for (int i = 0; i < g.lalrStates().size(); i++) {
            List<Object> v = new ArrayList<>(List.of(i, EMPTY));
            for (LalrAction a : g.lalrState(i).actions()) {
                v.add(a.symbolId());
                v.add(a.type().code());
                v.add(a.target());
                v.add(EMPTY);
            }
            write(buf, 'L', v);
        }
        out.write(buf.toByteArray());
    }

    // ----------------------------------------------------------------------------------------------- read

    @Override
    public CompiledGrammar read(InputStream in) throws IOException {
        ByteBuffer bb = GoldRecords.buffer(in.readAllBytes());
        try {
            return parse(bb);
        } catch (java.nio.BufferUnderflowException e) {
            throw new IOException("Unexpected end of CGT file");
        } catch (IllegalArgumentException | IndexOutOfBoundsException | ClassCastException e) {
            throw new IOException("Malformed CGT file: " + e.getMessage(), e);
        }
    }

    private CompiledGrammar parse(ByteBuffer bb) throws IOException {
        String header = GoldRecords.readString(bb);
        if (!HEADER.equals(header)) {
            throw new IOException("Not a CGT v1.0 file; header was \"" + header + "\"");
        }
        List<GoldRecords.Rec> recs = GoldRecords.readAll(bb, false);

        GrammarProperties props = null;
        int[] counts = null;
        int start = 0;
        int initDfa = 0;
        int initLalr = 0;
        CharSet[] sets = null;
        Symbol[] symbols = null;
        Production[] prods = null;
        DfaState[] dfa = null;
        LalrState[] lalr = null;
        for (GoldRecords.Rec r : recs) {
            switch (r.type()) {
                case 'P' -> {
                    props = new GrammarProperties(r.s(0), r.s(1), r.s(2), r.s(3), r.b(4));
                    start = r.i(5);
                }
                case 'T' -> {
                    counts = new int[] {r.i(0), r.i(1), r.i(2), r.i(3), r.i(4)};
                    symbols = new Symbol[counts[0]];
                    sets = new CharSet[counts[1]];
                    prods = new Production[counts[2]];
                    dfa = new DfaState[counts[3]];
                    lalr = new LalrState[counts[4]];
                }
                case 'I' -> {
                    initDfa = r.i(0);
                    initLalr = r.i(1);
                }
                case 'C' -> sets[r.i(0)] = CharSet.of(r.s(1));
                case 'S' -> {
                    SymbolKind kind = SymbolKind.fromCode(r.i(2));
                    if (kind == SymbolKind.COMMENT_LINE) {
                        kind = SymbolKind.GROUP_START;
                    }
                    symbols[r.i(0)] = Symbol.create(r.i(0), r.s(1), kind);
                }
                case 'R' -> {
                    List<Integer> body = new ArrayList<>();
                    for (int k = 3; k < r.values().size(); k++) {
                        body.add(r.i(k));
                    }
                    prods[r.i(0)] = new Production(r.i(0), r.i(1), body);
                }
                case 'D' -> {
                    DfaState.Builder b = DfaState.builder();
                    if (r.b(1)) {
                        b.accept(r.i(2));
                    }
                    for (int k = 4; k + 1 < r.values().size(); k += 3) {
                        b.edge(r.i(k), r.i(k + 1));
                    }
                    dfa[r.i(0)] = b.build();
                }
                case 'L' -> {
                    List<LalrAction> actions = new ArrayList<>();
                    for (int k = 2; k + 2 < r.values().size(); k += 4) {
                        actions.add(LalrAction.of(LalrActionType.fromCode(r.i(k + 1)), r.i(k), r.i(k + 2)));
                    }
                    lalr[r.i(0)] = new LalrState(actions);
                }
                default -> throw new IOException("Unknown record type '" + r.type() + "'");
            }
        }
        if (props == null || counts == null) {
            throw new IOException("CGT file lacks Parameters or TableCounts");
        }
        List<Symbol> symbolList = List.of(symbols);
        return CompiledGrammar.builder()
                .properties(props).symbols(symbolList).charSets(List.of(sets)).productions(List.of(prods))
                .dfaStates(List.of(dfa)).lalrStates(List.of(lalr)).groups(rebuildGroups(symbolList))
                .startSymbol(start).initialDfaState(initDfa).initialLalrState(initLalr).build();
    }

    /** Rebuilds groups from symbol names, since CGT v1.0 stores no group records. */
    private static List<LexicalGroup> rebuildGroups(List<Symbol> symbols) {
        List<LexicalGroup> groups = new ArrayList<>();
        for (Symbol s : symbols) {
            if (s.kind() != SymbolKind.GROUP_START) {
                continue;
            }
            String n = s.name();
            String lower = n.toLowerCase(java.util.Locale.ROOT);
            boolean line = lower.endsWith(" line");
            String prefix = line ? n.substring(0, n.length() - 5)
                    : lower.endsWith(" start") ? n.substring(0, n.length() - 6) : n;
            int container = find(symbols, prefix, SymbolKind.TERMINAL, SymbolKind.NOISE);
            if (line) {
                int end = find(symbols, "NewLine", SymbolKind.TERMINAL, SymbolKind.NOISE);
                groups.add(new LexicalGroup(prefix + " Line", container, s.index(), end,
                        AdvanceMode.CHARACTER, EndingMode.OPEN, List.of()));
            } else {
                int end = find(symbols, prefix + " End", SymbolKind.GROUP_END);
                if (end < 0) {
                    end = symbols.stream().filter(x -> x.kind() == SymbolKind.GROUP_END)
                            .mapToInt(Symbol::index).findFirst().orElse(-1);
                }
                if (end < 0) {
                    continue;
                }
                groups.add(new LexicalGroup(prefix + " Block", container, s.index(), end,
                        AdvanceMode.CHARACTER, EndingMode.CLOSED, List.of()));
            }
        }
        return groups;
    }

    private static int find(List<Symbol> symbols, String name, SymbolKind... kinds) {
        for (Symbol s : symbols) {
            if (s.name().equalsIgnoreCase(name)) {
                for (SymbolKind k : kinds) {
                    if (s.kind() == k) {
                        return s.index();
                    }
                }
            }
        }
        return -1;
    }
}
