package com.goldparser.template.pgt;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Converts a GOLD program template into an equivalent Pebble template for
 * {@link com.goldparser.template.pebble.PebbleTemplateEngine}.
 *
 * <ul>
 *   <li>{@code ##SYMBOLS ... ##END-SYMBOLS} becomes {@code {% for symbol in symbols %} ... {% endfor %}};
 *       non-loop blocks (parameters, table headers) only decide which variables are in scope;</li>
 *   <li>{@code %Index%}, {@code %Name%}, ... become {@code {{ symbol.index }}}, {@code {{ grammar.name }}}, ...;
 *       {@code %ID%} becomes a name built like {@link IdentifierGenerator} builds it, from the template's
 *       {@code ##ID-*} settings: the model's identifier fields ({@code symbol.identifier}, {@code rule.idParts}),
 *       the {@code Uppercase}, {@code Lowercase} or {@code Capitalized} filter for the case, and the ordinal that
 *       keeps duplicate names apart;</li>
 *   <li>{@code ##DELIMITER} is written into the template: {@code %Delimiter%} becomes
 *       {@code {{ loop.last ? " " : "," }}}; the other settings are applied during conversion;</li>
 *   <li>text that would confuse Pebble ({@code {{}, {@code {%}, {@code {#}) is escaped; text that only looks like a
 *       variable stays as it is.</li>
 * </ul>
 *
 * <p>Known difference, reported as a warning: {@code .Padded} values are written without padding (Pebble cannot
 * measure the longest value of a loop). The output is otherwise identical to the PGT engine's.
 *
 * <p>Pebble drops the newline that follows a tag, so a line ending in a {@code {{ ... }}} gets its line terminator
 * written twice; exactly one survives.
 */
public final class PgtToPebbleConverter {

    /**
     * The converted template.
     *
     * @param template        Pebble source
     * @param outputExtension file extension the original template generates, without a dot
     * @param warnings        constructs that could not be converted exactly
     */
    public record Result(String template, String outputExtension, List<String> warnings) { }

    /**
     * @param pgtText    the program template text
     * @param sourceName name to mention in the header comment, e.g. the file name
     * @return the converted template
     * @throws com.goldparser.template.TemplateException if the program template is malformed
     */
    public Result convert(String pgtText, String sourceName) {
        PgtTemplate template = new PgtTemplateParser().parse(pgtText);
        Run run = new Run(template.lineSeparator());
        run.out.append("{# ").append(template.header().name().isEmpty() ? "Template" : template.header().name())
                .append(" - converted from ").append(sourceName).append(" by gold-parser-generator pgt2pebble #}")
                .append(run.newline);
        run.nodes(template.body(), null, RenderSettings.defaults());
        return new Result(run.out.toString(), template.header().fileExtension(), run.warnings);
    }

    /** A block being converted, innermost last. */
    private record Context(BlockKind kind, String variable, Context parent) { }

    /** State of one conversion. */
    private static final class Run {
        final StringBuilder out = new StringBuilder();
        final List<String> warnings = new ArrayList<>();
        final String newline;

        Run(String newline) {
            this.newline = newline;
        }

        void nodes(List<PgtTemplate.Node> nodes, Context context, RenderSettings settings) {
            RenderSettings current = settings;
            for (PgtTemplate.Node node : nodes) {
                if (node instanceof PgtTemplate.Text) {
                    line(((PgtTemplate.Text) node).content(), context, current);
                } else if (node instanceof PgtTemplate.SettingDirective) {
                    PgtTemplate.SettingDirective d = (PgtTemplate.SettingDirective) node;
                    current = current.with(d.setting(), d.value());
                } else {
                    block((PgtTemplate.Block) node, context, current);
                }
            }
        }

        void block(PgtTemplate.Block block, Context parent, RenderSettings settings) {
            RenderSettings local = settings;
            for (PgtTemplate.Node child : block.children()) {
                if (child instanceof PgtTemplate.SettingDirective) {
                    PgtTemplate.SettingDirective d = (PgtTemplate.SettingDirective) child;
                    local = local.with(d.setting(), d.value());
                }
            }
            BlockKind kind = block.kind();
            if (!kind.isLoop()) {
                nodes(block.children(), new Context(kind, null, parent), local);
                return;
            }
            String variable = loopVariable(kind);
            out.append("{% for ").append(variable).append(" in ").append(source(kind, parent))
                    .append(" %}").append(newline);
            nodes(block.children(), new Context(kind, variable, parent), local);
            out.append("{% endfor %}").append(newline);
        }

        /** Converts one template line; a line that ends with a tag gets a second terminator (see class comment). */
        void line(String text, Context context, RenderSettings settings) {
            boolean endsWithTag = false;
            int i = 0;
            while (i < text.length()) {
                char c = text.charAt(i);
                if (c == '%') {
                    int end = text.indexOf('%', i + 1);
                    if (end > i + 1 && isVariableName(text, i + 1, end)) {
                        Optional<String> expression = variable(text.substring(i + 1, end), context, settings);
                        if (expression.isPresent()) {
                            if (!expression.get().isEmpty()) {
                                out.append("{{ ").append(expression.get()).append(" }}");
                                endsWithTag = true;
                            }
                            i = end + 1;
                            continue;
                        }
                    }
                }
                if (c == '{' && i + 1 < text.length() && "{%#".indexOf(text.charAt(i + 1)) >= 0) {
                    out.append("{{ \"{\" }}");   // a literal brace that Pebble would read as the start of a tag
                    endsWithTag = true;
                } else {
                    out.append(c);
                    endsWithTag = false;
                }
                i++;
            }
            out.append(newline);
            if (endsWithTag) {
                out.append(newline);
            }
        }

        private static boolean isVariableName(String s, int from, int to) {
            for (int k = from; k < to; k++) {
                char c = s.charAt(k);
                if (!(Character.isLetterOrDigit(c) || c == '.' || c == '-')) {
                    return false;
                }
            }
            return true;
        }

        // ----- variables ---------------------------------------------------------------------------

        /** @return the Pebble expression for a PGT variable, empty string for "write nothing", or empty Optional */
        Optional<String> variable(String rawName, Context context, RenderSettings settings) {
            String key = Scope.normalize(rawName);
            Optional<String> direct = lookup(key, context, settings);
            if (direct.isPresent()) {
                return direct;
            }
            if (key.endsWith(".padded")) {
                Optional<String> base = lookup(key.substring(0, key.length() - ".padded".length()), context, settings);
                if (base.isPresent()) {
                    String warning = "'.Padded' variables are written without padding (Pebble cannot align "
                            + "values to the longest one in a loop)";
                    if (!warnings.contains(warning)) {
                        warnings.add(warning);
                    }
                }
                return base;
            }
            if (key.endsWith(".xml")) {
                return lookup(key.substring(0, key.length() - ".xml".length()), context, settings)
                        .map(e -> "(" + e + ") | XmlEscape");
            }
            return Optional.empty();
        }

        private Optional<String> lookup(String key, Context context, RenderSettings settings) {
            for (Context c = context; c != null; c = c.parent()) {
                Optional<String> found = expression(c, key, settings);
                if (found.isPresent()) {
                    return found;
                }
            }
            return Optional.empty();
        }

        private Optional<String> expression(Context c, String key, RenderSettings s) {
            String v = c.variable();
            if (v != null && key.equals("delimiter")) {
                return Optional.of(delimiter(s));
            }
            switch (c.kind()) {
                case PARAMETERS: return parameter(key, s);
                case SYMBOL_TABLE: return only(key, "count", "symbols | length");
                case RULE_TABLE: return only(key, "count", "rules | length");
                case CHAR_SET_TABLE: return only(key, "count", "charSets | length");
                case GROUP_TABLE: return only(key, "count", "groups | length");
                case DFA_TABLE:
                    return key.equals("initialstate") ? Optional.of("grammar.initialDfaState")
                            : only(key, "count", "dfaStates | length");
                case LALR_TABLE:
                    return key.equals("initialstate") ? Optional.of("grammar.initialLalrState")
                            : only(key, "count", "lalrStates | length");
                case SYMBOLS:
                    if (key.equals("id")) {
                        return Optional.of(identifier(v, false, s, s.symbolPrefix()));
                    }
                    if (key.equals("group")) {   // the group index, or the ##UNSET-VALUE text when there is none
                        return Optional.of(v + ".group | default(" + quote(s.unsetValue()) + ")");
                    }
                    return field(v, key, "index", "index", "value", "index", "name", "name", "kind", "legacyKind",
                            "type", "kind", "description", "description");
                case RULES:
                    if (key.equals("id")) {
                        return Optional.of(identifier(v, true, s, s.rulePrefix()));
                    }
                    return field(v, key, "index", "index", "value", "index", "description", "description",
                            "nonterminalindex", "nonterminalIndex", "symbolcount", "symbolCount");
                case RULE_SYMBOLS: return field(v, key, "symbolindex", "index");
                case CHAR_SETS: return charSet(v, key, s);
                case CHARS: return only(key, "unicodeindex", v);
                case DFA_STATES:
                    return field(v, key, "index", "index", "acceptindex", "acceptIndex", "edgecount", "edgeCount");
                case DFA_EDGES: return field(v, key, "charsetindex", "charSetIndex", "target", "target");
                case LALR_STATES: return field(v, key, "index", "index", "actioncount", "actionCount");
                case LALR_ACTIONS:
                    return field(v, key, "symbolindex", "symbolIndex", "action", "action",
                            "action.name", "actionName", "value", "value");
                case GROUPS:
                    return field(v, key, "index", "index", "name", "name", "container", "container",
                            "start", "start", "end", "end", "advance", "advance", "ending", "ending",
                            "nestingcount", "nestingCount");
                case NESTED_GROUPS: return only(key, "index", v);
                default: return Optional.empty();
            }
        }

        private Optional<String> parameter(String key, RenderSettings s) {
            switch (key) {
                case "name": return Optional.of("grammar.name");
                case "version": return Optional.of("grammar.version");
                case "author": return Optional.of("grammar.author");
                case "about": return Optional.of("grammar.about");
                case "casesensitive":
                    return Optional.of("grammar.caseSensitive ? " + quote(s.trueValue()) + " : " + quote(s.falseValue()));
                case "startsymbol": return Optional.of("grammar.startSymbol");
                case "characterset": return Optional.of("grammar.characterSet");
                case "charactermapping": return Optional.of("grammar.characterMapping");
                case "generatedby": return Optional.of("grammar.generatedBy");
                case "generateddate": return Optional.of("grammar.generatedDate");
                case "outputfile": return Optional.of("output.file");
                case "outputfilebase": return Optional.of("output.fileBase");
                case "outputfilepath": return Optional.of("output.filePath");
                case "outputpath": return Optional.of("output.path");
                default: return Optional.empty();
            }
        }

        private Optional<String> charSet(String v, String key, RenderSettings s) {
            switch (key) {
                case "chars.list": return Optional.of(v + ".chars | join(" + quote(listSeparator(s)) + ")");
                case "chars.rangelist": {
                    String joined = v + ".rangeParts | join(" + quote(listSeparator(s)) + ")";
                    return Optional.of(s.rangeChars().equals("..") ? joined
                            : "(" + joined + ") | replace({\"..\": " + quote(s.rangeChars()) + "})");
                }
                case "chars.xml": return Optional.of(v + ".charsXml");
                default: return field(v, key, "index", "index", "charcount", "charCount");
            }
        }

        /** @param pairs alternating PGT variable name and model field */
        private static Optional<String> field(String variable, String key, String... pairs) {
            for (int i = 0; i + 1 < pairs.length; i += 2) {
                if (pairs[i].equals(key)) {
                    return Optional.of(variable + "." + pairs[i + 1]);
                }
            }
            return Optional.empty();
        }

        private static Optional<String> only(String key, String expected, String expression) {
            return key.equals(expected) ? Optional.of(expression) : Optional.empty();
        }

        // ----- identifiers, delimiters, literals -------------------------------------------------------

        /**
         * The Pebble form of {@code %ID%}, built the way {@link IdentifierGenerator} builds the name: the converted
         * prefix and separator written out, then the identifier text from the model ({@code symbol.identifier}, or
         * {@code rule.idParts} joined by the separator, or only {@code rule.idHead} when rule bodies are off) in the
         * {@code ##ID-CASE}, and the ordinal that keeps duplicates apart (appended with no separator, only when it
         * is 2 or more).
         */
        private static String identifier(String variable, boolean rule, RenderSettings s, String rawPrefix) {
            String filter = caseFilter(s.idCase());
            String ordinal = variable + (rule && !s.idUseRuleBody() ? ".idHeadOrdinal" : ".idOrdinal");
            String body;
            if (!rule) {
                body = "(" + variable + ".identifier" + filter + ")";
            } else if (s.idUseRuleBody()) {
                body = "(" + variable + ".idParts" + filter + " | join(" + quote(s.idSeparator()) + "))";
            } else {
                body = "(" + variable + ".idHead" + filter + ")";
            }
            String prefix = IdentifierGenerator.prefix(s, rawPrefix);
            return (prefix.isEmpty() ? "" : quote(prefix) + " ~ ") + body
                    + " ~ (" + ordinal + " > 1 ? " + ordinal + " : \"\")";
        }

        /** The filter that applies an {@link IdCase} to identifier text. GOLD's camel case is all lower case. */
        private static String caseFilter(IdCase idCase) {
            switch (idCase) {
                case UPPER: return " | Uppercase";
                case LOWER:
                case CAMEL: return " | Lowercase";
                case PROPER: return " | Capitalized";
                default: return "";
            }
        }

        private static String delimiter(RenderSettings s) {
            String d = s.delimiter();
            if (d.isEmpty()) {
                return "";
            }
            return "loop.last ? " + quote(" ".repeat(d.length())) + " : " + quote(d);
        }

        private static String listSeparator(RenderSettings s) {
            return (s.delimiter().isEmpty() ? "," : s.delimiter()) + " ";
        }

        /** A Pebble string literal; Pebble has no escapes, so the quote character not used by the text is chosen. */
        private static String quote(String text) {
            return text.contains("\"") ? "'" + text + "'" : "\"" + text + "\"";
        }

        // ----- block structure -------------------------------------------------------------------------

        private static String loopVariable(BlockKind kind) {
            switch (kind) {
                case SYMBOLS: return "symbol";
                case RULES: return "rule";
                case RULE_SYMBOLS: return "ruleSymbol";
                case CHAR_SETS: return "charSet";
                case CHARS: return "code";
                case DFA_STATES: return "dfaState";
                case DFA_EDGES: return "edge";
                case LALR_STATES: return "lalrState";
                case LALR_ACTIONS: return "lalrAction";
                case GROUPS: return "group";
                default: return "nested";
            }
        }

        /** @return the Pebble collection a loop block iterates over */
        private static String source(BlockKind kind, Context parent) {
            switch (kind) {
                case SYMBOLS: return "symbols";
                case RULES: return "rules";
                case CHAR_SETS: return "charSets";
                case DFA_STATES: return "dfaStates";
                case LALR_STATES: return "lalrStates";
                case GROUPS: return "groups";
                case RULE_SYMBOLS: return parent.variable() + ".symbols";
                case CHARS: return parent.variable() + ".chars";
                case DFA_EDGES: return parent.variable() + ".edges";
                case LALR_ACTIONS: return parent.variable() + ".actions";
                default: return parent.variable() + ".nesting";
            }
        }
    }
}
