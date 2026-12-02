package com.goldparser.decompile;

import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GroupDef;
import com.goldparser.grammar.ProductionDef;
import com.goldparser.grammar.RegexNode;
import com.goldparser.grammar.SymbolRef;
import com.goldparser.grammar.TerminalDef;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.model.SymbolKind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Rebuilds a {@link GrammarDefinition} (what a {@code .grm} file says) from a {@link CompiledGrammar}. The rules and
 * the lexical groups are kept as they are; the pattern of each terminal is recovered from the lexer DFA (see
 * {@link LexerPatternExtractor}); names that the meta-language cannot write are adjusted. Compiling the result gives a
 * grammar that scans and parses the same way.
 */
public final class GrammarRebuilder {

    /**
     * The outcome of {@link #rebuild}.
     *
     * @param definition the grammar
     * @param warnings   what could not be rebuilt faithfully, one sentence each; empty if nothing was lost
     */
    public record Result(GrammarDefinition definition, List<String> warnings) { }

    private final LexerPatternExtractor extractor;

    /** A rebuilder that uses the default pattern extractor. */
    public GrammarRebuilder() {
        this(new LexerPatternExtractor());
    }

    /** @param extractor recovers the terminal patterns */
    public GrammarRebuilder(LexerPatternExtractor extractor) {
        this.extractor = extractor;
    }

    /**
     * @param grammar a compiled grammar
     * @return the grammar definition and the problems met on the way
     */
    public Result rebuild(CompiledGrammar grammar) {
        return new Run(grammar, extractor.extract(grammar)).rebuild();
    }

    /** A lexical group as it will be declared. */
    private record GroupPlan(LexicalGroup group, String prefix, boolean line, String name) { }

    /** The state of one rebuild. */
    private static final class Run {
        private final CompiledGrammar grammar;
        private final LexerPatternExtractor.Result lexer;
        private final List<String> warnings = new ArrayList<>();
        private final GrammarNames terminalNames = new GrammarNames();
        private final String[] names;
        private final List<GroupPlan> plans = new ArrayList<>();
        private final Map<Integer, GroupPlan> startOf = new HashMap<>();
        private final Map<Integer, GroupPlan> endOf = new HashMap<>();
        private final Map<Integer, String> containerPrefix = new HashMap<>();
        private final Set<String> extraContainers = new java.util.LinkedHashSet<>();
        private final Set<Integer> referenced = new HashSet<>();
        private final boolean caseSensitive;
        private int newlineSymbol = -1;
        private String newlineName;
        private boolean syntheticNewline;

        Run(CompiledGrammar grammar, LexerPatternExtractor.Result lexer) {
            this.grammar = grammar;
            this.lexer = lexer;
            this.caseSensitive = CaseSensitivity.of(grammar);
            this.names = new String[grammar.symbols().size()];
        }

        Result rebuild() {
            for (Production p : grammar.productions()) {
                p.body().stream().filter(i -> !grammar.symbol(i).isNonTerminal()).forEach(referenced::add);
            }
            reserveImplicitLiterals();
            planGroups();
            nameTerminals();
            nameNonTerminals();
            com.goldparser.model.GrammarProperties p = grammar.properties();
            GrammarDefinition definition = new GrammarDefinition(new com.goldparser.model.GrammarProperties(p.name(),
                    p.version(), p.author(), p.about(), caseSensitive),
                    names[grammar.startSymbolIndex()], terminals(), groups(), productions());
            return new Result(definition, List.copyOf(warnings));
        }

        // ----- names ---------------------------------------------------------------------------------

        /** A terminal that a rule uses and that matches its own name needs no declaration: the name is its text. */
        private boolean isImplicitLiteral(Symbol s) {
            RegexNode pattern = lexer.patterns().get(s.index());
            if (s.kind() != SymbolKind.TERMINAL || !referenced.contains(s.index())
                    || !(pattern instanceof RegexNode.Literal l) || l.text().chars().anyMatch(Character::isISOControl)) {
                return false;
            }
            return caseSensitive ? l.text().equals(s.name()) : l.text().equalsIgnoreCase(s.name());
        }

        private void reserveImplicitLiterals() {
            for (Symbol s : grammar.symbols()) {
                if (s.isTerminalLike() && isImplicitLiteral(s) && !isGroupSymbol(s.index())) {
                    names[s.index()] = s.name();
                    terminalNames.take(s.name());
                }
            }
        }

        private boolean isGroupSymbol(int symbol) {
            return grammar.groups().stream().anyMatch(g -> g.startSymbol() == symbol || g.endSymbol() == symbol
                    || g.containerSymbol() == symbol);
        }

        private void nameTerminals() {
            for (Symbol s : grammar.symbols()) {
                if (!s.isTerminalLike() || s.kind() == SymbolKind.END_OF_FILE || s.kind() == SymbolKind.ERROR
                        || names[s.index()] != null) {
                    continue;
                }
                boolean virtual = !lexer.patterns().containsKey(s.index());
                String fallback = "Terminal_" + s.index();
                String wanted = virtual ? GrammarNames.spaceless(s.name(), fallback)
                        : GrammarNames.declarable(s.name(), fallback);
                names[s.index()] = terminalNames.unique(wanted);
            }
        }

        private void nameNonTerminals() {
            GrammarNames nonTerminals = new GrammarNames();
            for (Symbol s : grammar.symbols()) {
                if (s.isNonTerminal()) {
                    names[s.index()] = nonTerminals.unique(GrammarNames.nonTerminal(s.name(), "Rule_" + s.index()));
                }
            }
        }

        // ----- lexical groups ------------------------------------------------------------------------

        private void planGroups() {
            Set<String> taken = new HashSet<>();
            for (LexicalGroup g : grammar.groups()) {
                boolean line = g.endSymbol() < 0 || grammar.symbol(g.endSymbol()).name().equalsIgnoreCase("NewLine");
                String label = g.name();
                if (!lexer.patterns().containsKey(g.startSymbol()) || !line && !lexer.patterns().containsKey(g.endSymbol())) {
                    warnings.add("Lexical group '" + label + "': its start or end could not be rebuilt; the group is left out");
                    continue;
                }
                if (startOf.containsKey(g.startSymbol())) {
                    warnings.add("Lexical group '" + label + "': its start is shared with another group; the group is left out");
                    continue;
                }
                String prefix = choosePrefix(g, line, taken);
                if (prefix == null) {
                    warnings.add("Lexical group '" + label + "': the meta-language has only one "
                            + (line ? "line" : "block") + " group per container; the group is left out");
                    continue;
                }
                taken.add(prefix.toLowerCase(Locale.ROOT) + (line ? "|line" : "|block"));
                GroupPlan plan = new GroupPlan(g, prefix, line, prefix + (line ? " Line" : " Block"));
                plans.add(plan);
                startOf.put(g.startSymbol(), plan);
                if (!line) {
                    endOf.put(g.endSymbol(), plan);
                } else if (g.endSymbol() >= 0) {
                    claimNewline(g, label);
                }
                reserveGroupNames(plan);
            }
            if (!plans.isEmpty() && plans.stream().anyMatch(GroupPlan::line) && newlineSymbol < 0) {
                syntheticNewline = true;
                newlineName = terminalNames.unique("NewLine");
            }
        }

        private void claimNewline(LexicalGroup g, String label) {
            if (newlineSymbol < 0) {
                newlineSymbol = g.endSymbol();
                newlineName = "NewLine";
                terminalNames.take(newlineName);
                names[newlineSymbol] = newlineName;
            } else if (newlineSymbol != g.endSymbol()) {
                warnings.add("Lexical group '" + label + "': it ends at a different terminal than the other line groups;"
                        + " it now ends at '" + newlineName + "'");
            }
        }

        /** @return a prefix for the group's terminals that is free, or {@code null} if the group cannot be declared */
        private String choosePrefix(LexicalGroup g, boolean line, Set<String> taken) {
            Symbol container = g.containerSymbol() >= 0 ? grammar.symbol(g.containerSymbol()) : null;
            String base = GrammarNames.declarable(container != null ? container.name() : stripGroupSuffix(g.name()),
                    "Group");
            String known = container == null ? null : containerPrefix.get(container.index());
            if (known != null) {
                return taken.contains(known.toLowerCase(Locale.ROOT) + (line ? "|line" : "|block")) ? null : known;
            }
            boolean mayRename = container == null || !referenced.contains(container.index());
            for (int n = 1; n <= (mayRename ? 99 : 1); n++) {
                String prefix = n == 1 ? base : base + " " + n;
                if (terminalNames.isFree(prefix) && terminalNames.isFree(prefix + (line ? " Line" : " Start"))
                        && (line || terminalNames.isFree(prefix + " End"))) {
                    return prefix;
                }
            }
            return null;
        }

        private void reserveGroupNames(GroupPlan plan) {
            LexicalGroup g = plan.group();
            if (!containerPrefix.containsValue(plan.prefix())) {
                terminalNames.take(plan.prefix());
                if (g.containerSymbol() >= 0 && !containerPrefix.containsKey(g.containerSymbol())
                        && names[g.containerSymbol()] == null) {
                    names[g.containerSymbol()] = plan.prefix();
                    containerPrefix.put(g.containerSymbol(), plan.prefix());
                } else {
                    extraContainers.add(plan.prefix());
                }
            }
            names[g.startSymbol()] = plan.prefix() + (plan.line() ? " Line" : " Start");
            terminalNames.take(names[g.startSymbol()]);
            if (!plan.line()) {
                names[g.endSymbol()] = plan.prefix() + " End";
                terminalNames.take(names[g.endSymbol()]);
            }
        }

        private static String stripGroupSuffix(String name) {
            String lower = name.toLowerCase(Locale.ROOT);
            return lower.endsWith(" block") || lower.endsWith(" line") ? name.substring(0, name.lastIndexOf(' ')) : name;
        }

        // ----- result ----------------------------------------------------------------------------------

        private List<TerminalDef> terminals() {
            List<TerminalDef> out = new ArrayList<>();
            for (Symbol s : grammar.symbols()) {
                if (!s.isTerminalLike() || s.kind() == SymbolKind.END_OF_FILE || s.kind() == SymbolKind.ERROR) {
                    continue;
                }
                int i = s.index();
                RegexNode pattern = lexer.patterns().get(i);
                if (containerPrefix.containsKey(i)) {
                    out.add(new TerminalDef(names[i], null, plainKind(s), true));
                } else if (startOf.containsKey(i)) {
                    out.add(new TerminalDef(names[i], pattern, SymbolKind.GROUP_START, false));
                } else if (endOf.containsKey(i)) {
                    out.add(new TerminalDef(names[i], pattern, SymbolKind.GROUP_END, false));
                } else if (pattern == null) {
                    if (lexer.unrecovered().contains(i)) {
                        warnings.add("Terminal '" + s.name() + "': its pattern is too complex to rebuild; declared virtual,"
                                + " so the lexer no longer produces it");
                    }
                    out.add(new TerminalDef(names[i], null, plainKind(s), true));
                } else if (!isImplicitLiteral(s)) {
                    out.add(new TerminalDef(names[i], pattern, plainKind(s), false));
                }
            }
            for (String prefix : extraContainers) {
                out.add(new TerminalDef(prefix, null, SymbolKind.NOISE, true));
            }
            if (syntheticNewline) {
                RegexNode cr = RegexNode.set(CharSet.ofChar('\r'));
                RegexNode lf = RegexNode.set(CharSet.ofChar('\n'));
                out.add(new TerminalDef(newlineName, RegexNode.alt(RegexNode.seq(cr, lf), cr, lf), SymbolKind.NOISE, false));
            }
            return out;
        }

        /** @return TERMINAL or NOISE: the kinds a terminal that is not part of a group can have */
        private static SymbolKind plainKind(Symbol s) {
            return s.kind() == SymbolKind.NOISE ? SymbolKind.NOISE : SymbolKind.TERMINAL;
        }

        private List<GroupDef> groups() {
            List<GroupDef> out = new ArrayList<>();
            for (GroupPlan p : plans) {
                LexicalGroup g = p.group();
                List<String> nesting = new ArrayList<>();
                for (int n : g.nesting()) {
                    plans.stream().filter(q -> q.group() == grammar.groups().get(n)).findFirst()
                            .ifPresent(q -> nesting.add(q.name()));
                }
                boolean all = !plans.isEmpty() && nesting.size() == plans.size();
                out.add(new GroupDef(p.name(), p.prefix(), names[g.startSymbol()],
                        p.line() ? newlineName : names[g.endSymbol()], p.line(), g.advance(), g.ending(),
                        all ? List.of(GroupDef.ALL) : nesting));
            }
            return out;
        }

        private List<ProductionDef> productions() {
            List<ProductionDef> out = new ArrayList<>();
            for (Production p : grammar.productions()) {
                List<SymbolRef> body = new ArrayList<>();
                for (int i : p.body()) {
                    body.add(grammar.symbol(i).isNonTerminal() ? SymbolRef.nonTerminal(names[i])
                            : SymbolRef.terminal(names[i]));
                }
                out.add(new ProductionDef(names[p.head()], body));
            }
            return out;
        }
    }
}
