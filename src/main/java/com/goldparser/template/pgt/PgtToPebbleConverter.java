package com.goldparser.template.pgt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Converts a GOLD program template into an equivalent Pebble template for
 * {@link com.goldparser.template.pebble.PebbleTemplateEngine}.
 *
 * <ul>
 *   <li>{@code ##SYMBOLS ... ##END-SYMBOLS} becomes {@code {% for symbol in symbols %} ... {% endfor %}};
 *       non-loop blocks (parameters, table headers) only decide which variables are in scope;</li>
 *   <li>{@code %Index%}, {@code %Name%}, ... become {@code {{ symbol.index }}}, {@code {{ grammar.name }}}, ...;
 *       the output file variables work everywhere, as in GOLD;</li>
 *   <li>{@code %ID%} becomes a name built like {@link IdentifierGenerator} builds it, from the template's
 *       {@code ##ID-*} settings in effect where the loop starts: the model's identifier fields
 *       ({@code symbol.identifier}, {@code rule.idParts}), the {@code Uppercase}, {@code Lowercase} or
 *       {@code Capitalized} filter for the case, and the ordinal that keeps duplicate names apart;</li>
 *   <li>settings are global and sequential, as in GOLD: {@code ##DELIMITER} written into the template turns
 *       {@code %Delimiter%} into {@code {{ loop.last ? " " : "," }}} from that line on, whichever block it is in;</li>
 *   <li>{@code %Col:n%} becomes {@code {{ col(n) }}}; {@code %%} is a literal percent sign;</li>
 *   <li>the percent sign is read the way GOLD reads it: it starts a variable name that runs to the next percent
 *       sign or to the end of the line <em>including its line break</em>, and a name that is not a variable
 *       produces nothing (reported as a warning);</li>
 *   <li>text that would confuse Pebble ({@code {{}, {@code {%}, {@code {#}) is escaped.</li>
 * </ul>
 *
 * <p>Known difference, reported as a warning: {@code %ID.Padded%} is written without padding (Pebble cannot measure
 * the longest name in a loop). Settings that change <em>inside</em> a loop body take effect at their line in the
 * converted template, so text above the line sees the old value on every pass, where GOLD shows it the new value from
 * the second pass on.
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
        run.nodes(template.body(), null);
        return new Result(run.out.toString(), template.header().fileExtension(), run.warnings);
    }

    /**
     * A block being converted, innermost last.
     *
     * @param entry the settings in effect where the block started (constant names are fixed then)
     */
    private record Context(BlockKind kind, String variable, Context parent, RenderSettings entry) { }

    /** State of one conversion. */
    private static final class Run {
        final StringBuilder out = new StringBuilder();
        final List<String> warnings = new ArrayList<>();
        final String newline;
        /** The settings in effect at this point of the template; global, as in GOLD. */
        RenderSettings settings = RenderSettings.defaults();

        Run(String newline) {
            this.newline = newline;
        }

        void warn(String message) {
            if (!warnings.contains(message)) {
                warnings.add(message);
            }
        }

        void nodes(List<PgtTemplate.Node> nodes, Context context) {
            for (PgtTemplate.Node node : nodes) {
                if (node instanceof PgtTemplate.Text) {
                    line(((PgtTemplate.Text) node).content(), context);
                } else if (node instanceof PgtTemplate.SettingDirective) {
                    PgtTemplate.SettingDirective d = (PgtTemplate.SettingDirective) node;
                    settings = settings.with(d.setting(), d.value());
                } else {
                    block((PgtTemplate.Block) node, context);
                }
            }
        }

        void block(PgtTemplate.Block block, Context parent) {
            BlockKind kind = block.kind();
            if (!kind.isLoop()) {
                nodes(block.children(), new Context(kind, null, parent, settings));
                return;
            }
            String variable = loopVariable(kind);
            out.append("{% for ").append(variable).append(" in ").append(source(kind, parent))
                    .append(" %}").append(newline);
            nodes(block.children(), new Context(kind, variable, parent, settings));
            out.append("{% endfor %}").append(newline);
        }

        /**
         * Converts one template line the way {@link Scope#substitute} reads it: the scan covers the line
         * terminator too. A line that ends with a tag gets a second terminator (see class comment).
         */
        void line(String content, Context context) {
            String text = content + newline;
            boolean afterTag = false;
            int i = 0;
            while (i < text.length()) {
                if (i == content.length() && afterTag) {
                    out.append(newline);
                }
                char c = text.charAt(i);
                if (c == '%') {
                    int end = text.indexOf('%', i + 1);
                    String name = end < 0 ? text.substring(i + 1) : text.substring(i + 1, end);
                    i = end < 0 ? text.length() : end + 1;
                    String expression = percent(name, context);
                    if (expression == null) {
                        out.append('%');            // a blank name is one literal percent sign
                        afterTag = false;
                    } else if (!expression.isEmpty()) {
                        out.append("{{ ").append(expression).append(" }}");
                        afterTag = true;
                    }
                    continue;
                }
                if (c == '{' && i + 1 < text.length() && "{%#".indexOf(text.charAt(i + 1)) >= 0) {
                    out.append("{{ \"{\" }}");   // a literal brace that Pebble would read as the start of a tag
                    afterTag = true;
                } else {
                    out.append(c);
                    afterTag = false;
                }
                i++;
            }
        }

        /**
         * @return the Pebble expression for what GOLD writes for the text between two percent signs; an empty
         *         string when it writes nothing; {@code null} when it writes a literal percent sign
         */
        private String percent(String name, Context context) {
            if (name.toUpperCase(Locale.ROOT).startsWith("COL:")) {
                int column = (int) Math.rint(Scope.parseNumber(name.substring(4)));
                return "col(" + column + ")";
            }
            if (name.isBlank()) {
                return null;
            }
            Optional<String> expression = variable(name, context);
            if (expression.isEmpty()) {
                warn("'%" + name.strip() + "%' is not a variable; GOLD writes nothing for it, and so does the "
                        + "converted template");
                return "";
            }
            return expression.get();
        }

        // ----- variables ---------------------------------------------------------------------------

        private Optional<String> variable(String rawName, Context context) {
            String key = Scope.normalize(rawName);
            Optional<String> direct = lookup(key, context);
            if (direct.isPresent()) {
                return direct;
            }
            if (key.endsWith(".xml")) {
                return lookup(key.substring(0, key.length() - ".xml".length()), context)
                        .map(e -> "(" + e + ") | XmlEscape");
            }
            return Optional.empty();
        }

        private Optional<String> lookup(String key, Context context) {
            for (Context c = context; c != null; c = c.parent()) {
                Optional<String> found = expression(c, key);
                if (found.isPresent()) {
                    return found;
                }
            }
            return output(key);
        }

        /** The output file variables, visible everywhere. */
        private static Optional<String> output(String key) {
            switch (key) {
                case "outputfile": return Optional.of("output.file");
                case "outputfilebase": return Optional.of("output.fileBase");
                case "outputfilepath": return Optional.of("output.filePath");
                case "outputpath": return Optional.of("output.path");
                default: return Optional.empty();
            }
        }

        private Optional<String> expression(Context c, String key) {
            String v = c.variable();
            if (v != null && key.equals("delimiter")) {
                return Optional.of(delimiter());
            }
            switch (c.kind()) {
                case PARAMETERS: return parameter(key);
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
                case SYMBOLS: return symbol(c, key);
                case RULES: return rule(c, key);
                case RULE_SYMBOLS: return field(v, key, "symbolindex", "index");
                case CHAR_SETS: return charSet(v, key);
                case CHARS: return only(key, "unicodeindex", v);
                case DFA_STATES:
                    return field(v, key, "index", "index", "acceptindex", "acceptIndex", "edgecount", "edgeCount");
                case DFA_EDGES: return field(v, key, "charsetindex", "charSetIndex", "target", "target");
                case LALR_STATES: return field(v, key, "index", "index", "actioncount", "actionCount");
                case LALR_ACTIONS:
                    return field(v, key, "symbolindex", "symbolIndex", "action", "action",
                            "actionname", "actionName", "action.name", "actionName", "value", "value");
                case GROUPS:
                    if (key.equals("nestinglist")) {
                        return Optional.of(v + ".nesting | join(" + quote(settings.delimiter()) + ")");
                    }
                    return field(v, key, "index", "index", "name", "name", "container", "container",
                            "start", "start", "end", "end", "advance", "advance", "ending", "ending",
                            "nestingcount", "nestingCount");
                case NESTED_GROUPS:
                    return field(v, key, "nestedindex", "position", "nestedname", "name", "index", "index");
                default: return Optional.empty();
            }
        }

        private Optional<String> symbol(Context c, String key) {
            String v = c.variable();
            switch (key) {
                case "id": return Optional.of(identifier(v, false, c.entry(), c.entry().symbolPrefix()));
                case "id.padded": return Optional.of(unpadded(identifier(v, false, c.entry(), c.entry().symbolPrefix())));
                case "group": return Optional.of(v + ".group | default(" + quote(settings.unsetValue()) + ")");
                case "group.padded": return Optional.of(v + ".paddedGroup | default(" + quote(settings.unsetValue()) + ")");
                default:
                    return field(v, key, "index", "index", "value", "index", "value.padded", "paddedIndex",
                            "name", "name", "kind", "legacyKind", "type", "kind", "description", "description");
            }
        }

        private Optional<String> rule(Context c, String key) {
            String v = c.variable();
            switch (key) {
                case "id": return Optional.of(identifier(v, true, c.entry(), c.entry().rulePrefix()));
                case "id.padded": return Optional.of(unpadded(identifier(v, true, c.entry(), c.entry().rulePrefix())));
                case "symbollist": return Optional.of(v + ".symbolIndices | join(" + quote(settings.delimiter()) + ")");
                default:
                    return field(v, key, "index", "index", "value", "index", "value.padded", "paddedIndex",
                            "description", "description", "name", "name", "nonterminalindex", "nonterminalIndex",
                            "symbolcount", "symbolCount");
            }
        }

        /** {@code %ID.Padded%} cannot be padded to the longest name in Pebble; say so, once. */
        private String unpadded(String identifierExpression) {
            warn("'ID.Padded' is written without padding (Pebble cannot align values to the longest one in a loop)");
            return identifierExpression;
        }

        private Optional<String> parameter(String key) {
            switch (key) {
                case "name": return Optional.of("grammar.name");
                case "version": return Optional.of("grammar.version");
                case "author": return Optional.of("grammar.author");
                case "about": return Optional.of("grammar.about");
                case "casesensitive":
                    return Optional.of("grammar.caseSensitive ? " + quote(settings.trueValue()) + " : "
                            + quote(settings.falseValue()));
                case "startsymbol": return Optional.of("grammar.startSymbol");
                case "characterset": return Optional.of("grammar.characterSet");
                case "charactermapping": return Optional.of("grammar.characterMapping");
                case "generatedby": return Optional.of("grammar.generatedBy");
                case "generateddate": return Optional.of("grammar.generatedDate");
                default: return Optional.empty();
            }
        }

        private Optional<String> charSet(String v, String key) {
            String separator = quote(settings.delimiter());
            switch (key) {
                case "chars.list": return Optional.of(v + ".chars | join(" + separator + ")");
                case "chars.rangelist": {
                    String joined = v + ".rangeParts | join(" + separator + ")";
                    return Optional.of(settings.rangeChars().equals("..") ? joined
                            : "(" + joined + ") | replace({\"..\": " + quote(settings.rangeChars()) + "})");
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
         * is 2 or more). The settings are those in effect where the loop started, as in GOLD.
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

        private String delimiter() {
            String d = settings.delimiter();
            if (d.isEmpty()) {
                return "";
            }
            return "loop.last ? " + quote(" ".repeat(d.length())) + " : " + quote(d);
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
                default: return parent.variable() + ".nestedGroups";
            }
        }
    }
}
