package com.goldparser.decompile;

import com.goldparser.grammar.GrammarBuilder;
import com.goldparser.grammar.GrammarDefinition;
import com.goldparser.grammar.GroupDef;
import com.goldparser.grammar.ProductionDef;
import com.goldparser.grammar.RegexNode;
import com.goldparser.grammar.SymbolRef;
import com.goldparser.grammar.TerminalDef;
import com.goldparser.model.AdvanceMode;
import com.goldparser.model.EndingMode;
import com.goldparser.model.SymbolKind;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Writes a {@link GrammarDefinition} as GOLD meta-language source ({@code .grm}) that the grammar parser reads back
 * into the same definition: properties, character sets, terminals, lexical groups and rules.
 *
 * <p>What the parser derives by itself is left out: the container terminal of a lexical group, and a
 * {@code Type} attribute that only repeats the default for the terminal's name.
 */
public final class GrammarSourceWriter {
    private static final String LINE_END = "\n";

    /**
     * @param comments whether to add comments that explain the sections
     * @param header   lines of a comment at the top of the file (written only with {@code comments})
     */
    public record Options(boolean comments, List<String> header) {
        public Options {
            header = List.copyOf(header);
        }

        /** @return options with comments and no header */
        public static Options defaults() {
            return new Options(true, List.of());
        }
    }

    private final Options options;

    /** A writer with {@link Options#defaults()}. */
    public GrammarSourceWriter() {
        this(Options.defaults());
    }

    /** @param options what to write besides the grammar */
    public GrammarSourceWriter(Options options) {
        this.options = options;
    }

    /**
     * @param def a grammar definition
     * @return its source
     */
    public String write(GrammarDefinition def) {
        return new Run(def).write();
    }

    /** The state of one write. */
    private final class Run {
        private final GrammarDefinition def;
        private final StringBuilder out = new StringBuilder();
        private final SetExpressions sets;
        private final Set<String> containers = new HashSet<>();
        private final Set<String> referenced = new HashSet<>();
        private final boolean hasLineGroup;

        Run(GrammarDefinition def) {
            this.def = def;
            this.sets = new SetExpressions();
            def.groups().forEach(g -> containers.add(key(g.container())));
            def.productions().forEach(p -> p.body().stream().filter(r -> r instanceof SymbolRef.TerminalRef)
                    .forEach(r -> referenced.add(key(r.name()))));
            hasLineGroup = def.groups().stream().anyMatch(GroupDef::line);
        }

        String write() {
            if (options.comments()) {
                options.header().forEach(h -> line("! " + h));
                if (!options.header().isEmpty()) {
                    blank();
                }
            }
            properties();
            List<String> terminalLines = terminals();
            sets();
            lines(terminalLines);
            attributes();
            rules();
            return out.toString();
        }

        // ----- properties ----------------------------------------------------------------------------

        private void properties() {
            property("Name", def.properties().name());
            property("Version", def.properties().version());
            property("Author", def.properties().author());
            property("About", def.properties().about());
            line("\"Case Sensitive\" = " + (def.properties().caseSensitive() ? "True" : "False"));
            if (def.terminals().stream().noneMatch(t -> t.name().equalsIgnoreCase("Whitespace"))) {
                line("\"Auto Whitespace\" = False");
            }
            line("\"Start Symbol\" = <" + def.startSymbol() + ">");
            List<String> virtual = def.terminals().stream().filter(t -> t.virtual() && !containers.contains(key(t.name())))
                    .map(TerminalDef::name).toList();
            if (!virtual.isEmpty()) {
                if (options.comments()) {
                    line("! The lexer never produces these terminals; the rules still use them.");
                }
                line("\"Virtual Terminals\" = " + String.join(" ", virtual));
            }
            blank();
        }

        private void property(String name, String value) {
            if (value == null || value.isEmpty()) {
                return;
            }
            List<String> parts = new ArrayList<>();
            for (String part : value.split("\n", -1)) {
                if (!part.isEmpty()) {
                    parts.add(quote(part));
                }
            }
            if (!parts.isEmpty()) {
                line(String.format("\"%s\" = %s", name, String.join(" | ", parts)));
            }
        }

        // ----- terminals and sets --------------------------------------------------------------------

        /** @return the terminal definitions; also asks {@link #sets} for every set they use */
        private List<String> terminals() {
            List<String> lines = new ArrayList<>();
            for (TerminalDef t : def.terminals()) {
                if (t.virtual() || containers.contains(key(t.name())) && t.regex() == null) {
                    continue;
                }
                lines.add(t.name() + " = " + pattern(t.regex()));
            }
            return lines;
        }

        private void sets() {
            if (sets.definitions().isEmpty()) {
                return;
            }
            if (options.comments()) {
                line("! Character sets that the patterns below needed.");
            }
            sets.definitions().forEach((name, expression) -> line("{" + name + "} = " + expression));
            blank();
        }

        private void lines(List<String> terminalLines) {
            if (terminalLines.isEmpty()) {
                return;
            }
            if (options.comments()) {
                line("! Terminals. The patterns were derived from the lexer's automaton, so they may not look like the");
                line("! original ones. A terminal that matches its own name is declared where the rules use it.");
            }
            terminalLines.forEach(this::line);
            blank();
        }

        private void attributes() {
            List<String> lines = new ArrayList<>();
            for (TerminalDef t : def.terminals()) {
                if (t.kind() == SymbolKind.GROUP_START || t.kind() == SymbolKind.GROUP_END) {
                    continue;
                }
                SymbolKind implied = GrammarBuilder.impliedKind(t.name(), containers.contains(key(t.name())),
                        hasLineGroup, referenced.contains(key(t.name())));
                if (t.kind() != implied) {
                    lines.add(t.name() + " @= { Type = " + (t.kind() == SymbolKind.NOISE ? "Noise" : "Content") + " }");
                }
            }
            for (GroupDef g : def.groups()) {
                groupAttributes(g).ifPresent(a -> lines.add(g.name() + " @= { " + a + " }"));
            }
            if (lines.isEmpty()) {
                return;
            }
            if (options.comments()) {
                line("! Attributes that differ from what the meta-language assumes.");
            }
            lines.forEach(this::line);
            blank();
        }

        private java.util.Optional<String> groupAttributes(GroupDef g) {
            List<String> items = new ArrayList<>();
            if (g.advance() != AdvanceMode.CHARACTER) {
                items.add("Advance = Token");
            }
            if (g.ending() != (g.line() ? EndingMode.OPEN : EndingMode.CLOSED)) {
                items.add("Ending = " + (g.ending() == EndingMode.OPEN ? "Open" : "Closed"));
            }
            if (!g.nesting().isEmpty()) {
                if (g.nesting().contains(GroupDef.ALL)) {
                    items.add("Nesting = All");
                } else if (g.nesting().equals(List.of(g.name()))) {
                    items.add("Nesting = Self");
                } else {
                    items.add("Nesting = {" + String.join(", ", g.nesting()) + "}");
                }
            }
            return items.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(String.join(", ", items));
        }

        // ----- patterns ------------------------------------------------------------------------------

        private String pattern(RegexNode n) {
            if (n instanceof RegexNode.Alternation a) {
                return String.join(" | ", a.options().stream().map(this::sequence).toList());
            }
            return sequence(n);
        }

        private String sequence(RegexNode n) {
            if (n instanceof RegexNode.Sequence s) {
                return String.join(" ", s.parts().stream().map(this::atom).toList());
            }
            return atom(n);
        }

        /** A pattern that can take a postfix operator or sit in a sequence. */
        private String atom(RegexNode n) {
            if (n instanceof RegexNode.Alternation) {
                return "(" + pattern(n) + ")";
            }
            if (n instanceof RegexNode.Sequence) {
                return "(" + sequence(n) + ")";
            }
            if (n instanceof RegexNode.ZeroOrMore z) {
                return operand(z.inner()) + "*";
            }
            if (n instanceof RegexNode.OneOrMore o) {
                return operand(o.inner()) + "+";
            }
            if (n instanceof RegexNode.ZeroOrOne o) {
                return operand(o.inner()) + "?";
            }
            if (n instanceof RegexNode.Chars c) {
                boolean plainChar = c.set().size() == 1
                        && (def.properties().caseSensitive() || !RegexAlgebra.isCased(c.set().ranges().get(0).lo()));
                return plainChar ? literal(c.set().toRawChars()) : sets.reference(c.set());
            }
            return literal(((RegexNode.Literal) n).text());
        }

        private String operand(RegexNode inner) {
            String text = atom(inner);
            boolean single = inner instanceof RegexNode.Chars
                    || inner instanceof RegexNode.Literal l && l.text().length() == 1 && !text.contains(" ");
            return single || text.startsWith("(") ? text : "(" + text + ")";
        }

        /** Text in quotes; characters that cannot be quoted are written as sets between the quoted parts. */
        private String literal(String text) {
            List<String> parts = new ArrayList<>();
            StringBuilder run = new StringBuilder();
            for (char c : text.toCharArray()) {
                if (c >= 0x20 && c < 0x7F || Character.isLetterOrDigit(c)) {
                    run.append(c);
                    continue;
                }
                if (run.length() > 0) {
                    parts.add(quote(run.toString()));
                    run.setLength(0);
                }
                parts.add(sets.predefinedChar(c).map(n -> "{" + n + "}").orElse("{#" + (int) c + "}"));
            }
            if (run.length() > 0) {
                parts.add(quote(run.toString()));
            }
            return String.join(" ", parts);
        }

        // ----- rules ---------------------------------------------------------------------------------

        private void rules() {
            if (options.comments()) {
                line("! Rules");
            }
            List<ProductionDef> run = new ArrayList<>();
            for (ProductionDef p : def.productions()) {
                if (!run.isEmpty() && !run.get(0).head().equals(p.head())) {
                    rule(run);
                    run.clear();
                }
                run.add(p);
            }
            if (!run.isEmpty()) {
                rule(run);
            }
        }

        private void rule(List<ProductionDef> alternatives) {
            String head = "<" + alternatives.get(0).head() + ">";
            String indent = " ".repeat(head.length() + 1);
            for (int i = 0; i < alternatives.size(); i++) {
                String body = String.join(" ", alternatives.get(i).body().stream().map(this::reference).toList());
                String prefix = i == 0 ? head + " ::=" : indent + "|";
                line(body.isEmpty() ? prefix : prefix + " " + body);
            }
        }

        private String reference(SymbolRef r) {
            if (r instanceof SymbolRef.NonTerminalRef) {
                return "<" + r.name() + ">";
            }
            return r.name().matches("[A-Za-z0-9_]+") ? r.name() : quote(r.name());
        }

        // ----- text ----------------------------------------------------------------------------------

        private void line(String text) {
            out.append(text).append(LINE_END);
        }

        private void blank() {
            if (out.length() > 0 && !out.toString().endsWith(LINE_END + LINE_END)) {
                out.append(LINE_END);
            }
        }

        private static String quote(String text) {
            return "'" + text.replace("'", "''") + "'";
        }

        private static String key(String name) {
            return name.toLowerCase(Locale.ROOT);
        }
    }
}
