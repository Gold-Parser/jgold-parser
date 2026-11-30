package com.goldparser.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * {@code inspect}: shows every record of a GOLD Parser v1.0 (.cgt) or v5.0 (.egt) file as a tree, optionally
 * grouped by kind, with the raw field values, an integrity check, or only the differences to a second file. The
 * kind of file is taken from its header, not from its name. A file that stops making sense half way still yields
 * the tree of the records before the damage.
 */
public final class InspectCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--out", "--diff", "--state");
    private static final Set<String> FLAG_OPTIONS = Set.of("--no-filename", "--group", "--raw", "--no-resolve",
            "--ascii", "--diff-index", "-p", "--parameters", "-s", "--symbols", "-t", "--terminals", "-n",
            "--nonterminals", "-g", "--groups", "-r", "--rules", "-d", "--dfa", "-l", "--lalr", "-f", "--flags",
            "-c", "--check", "-a", "--all", "--summary", "--full", "--check-all");
    private static final String[] KINDS = {"NON_TERMINAL", "TERMINAL", "NOISE", "END_OF_FILE", "GROUP_START",
        "GROUP_END", "COMMENT_LINE", "ERROR"};
    private static final int SHORT_RANGES = 12;
    private static final int CHECK_LIMIT = 25;

    @Override
    public String name() {
        return "inspect";
    }

    @Override
    public String description() {
        return "Show every record of a CGT|EGT file as a tree, check it, or compare two files";
    }

    @Override
    public String help() {
        return """
                Dump every record of a GOLD Parser v1.0 or v5.0 file as a tree.

                Usage:

                  %s inspect [options] <inputfile>.cgt|egt [options]
                  %s inspect grammar.cgt                  tree on screen
                  %s inspect grammar.egt -o grammar.txt   tree in a UTF-8 file
                  %s inspect grammar.egt --group --raw --ascii
                  %s inspect a.cgt --diff b.cgt           only the differences

                Options:
                  -o, --out <filename>  Write the tree to this UTF-8 file instead of the screen
                  --no-filename       Don't include the filename in the dump
                  --group             group records by type instead of file order
                  --raw               also show every raw field value of each record
                  --no-resolve        show bare indices instead of names
                  --ascii             draw the tree with plain ASCII characters
                  --diff FILE2        compare file.cgt (A) with FILE2 (B) and dump only
                                      the differences, as a tree
                  --diff-index        with --diff: match records by their index instead
                                      of by name
                  -p, --parameters    cgt parameters| egt properties
                  -s, --symbols       all symbols with their type
                  -t, --terminals     terminals
                  -n, --nonterminals  nonterminals, with their rule counts
                  -g, --groups        Lexical groups (Only valid in EGT files)
                  -r, --rules         rules (productions)
                  -d, --dfa           DFA (lexer) states, with the character sets
                  -l, --lalr          LALR (parser) states
                  -f, --flags         single-lexeme terminals, rule simplification flags
                  -c, --check         integrity check (dangling indices, EOF/Error symbols ...)
                  -a, --all           all sections above except --summary
                  --summary           file, header and a count of each table

                  Without any of the section options everything is shown, including --summary.

                  --state N           with --dfa / --lalr: only state number N
                  --full              do not shorten long character-set lists
                  --check-all         with --check: list every finding, not 25 per kind
                  -h, --help, /?      show this help

                Exit code (dump): 0 = whole file parsed, 1 = parsing stopped early (the
                partial tree is still printed), 2 = usage error or unreadable file.
                Exit code (--diff): 0 = no differences, 1 = differences found or a file
                stopped parsing early, 2 = usage error or unreadable file.

                --diff marks records only in B with [+], only in A with [-], and
                records that differ with [~] (lines: - from A, + from B).
                By default records are matched by name (symbols by name + type, rules by
                their text, character sets by their ranges, parameters by name); DFA and
                LALR states are matched by state number. --diff-index matches every
                record by its index instead.
                """.replace("%s", CommandLineRunner.PROGRAM);
    }

    // ----- command line ----------------------------------------------------------------------------

    private enum Sec { SUMMARY, PARAMS, SYMBOLS, GROUPS, CHARSETS, RULES, DFA, LALR, INITIAL, OTHER }

    /** The options of one run. */
    private record Opts(boolean group, boolean raw, boolean resolve, boolean ascii, boolean diffIndex, boolean full,
                        boolean checkAll, boolean all, boolean p, boolean s, boolean t, boolean n, boolean g,
                        boolean r, boolean d, boolean l, boolean f, boolean c, boolean summary, int state) {
        boolean nothingSelected() {
            return !(p || s || t || n || g || r || d || l || f || c || summary || all);
        }

        boolean everything() {
            return nothingSelected() || all;
        }
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        Arguments a = Arguments.parse(args, VALUE_OPTIONS, FLAG_OPTIONS);
        Path input = Path.of(a.singlePositional("CGT or EGT file"));
        int state = -1;
        if (a.value("--state").isPresent()) {
            try {
                state = Integer.parseInt(a.value("--state").get().trim());
            } catch (NumberFormatException e) {
                throw new UsageException("--state needs a state number");
            }
        }
        Opts o = new Opts(a.flag("--group"), a.flag("--raw"), !a.flag("--no-resolve"), a.flag("--ascii"),
                a.flag("--diff-index"), a.flag("--full"), a.flag("--check-all"), a.flag("-a", "--all"),
                a.flag("-p", "--parameters"), a.flag("-s", "--symbols"), a.flag("-t", "--terminals"),
                a.flag("-n", "--nonterminals"), a.flag("-g", "--groups"), a.flag("-r", "--rules"),
                a.flag("-d", "--dfa"), a.flag("-l", "--lalr"), a.flag("-f", "--flags"), a.flag("-c", "--check"),
                a.flag("--summary"), state);
        if (a.flag("--diff-index") && a.value("--diff").isEmpty()) {
            throw new UsageException("--diff-index needs --diff");
        }
        boolean noName = a.flag("--no-filename");

        Table first;
        Table second = null;
        try {
            first = Table.load(input);
            if (a.value("--diff").isPresent()) {
                second = Table.load(Path.of(a.value("--diff").get()));
            }
        } catch (IOException e) {
            err.println("error: " + e.getMessage());
            return ExitCodes.USAGE;
        }

        Node root;
        int exit;
        if (second == null) {
            root = new Node(noName ? first.header : "File: " + input.getFileName());
            new Tree(first, o).fill(root);
            exit = first.error == null ? ExitCodes.OK : ExitCodes.FAILURE;
        } else {
            Path other = Path.of(a.value("--diff").get());
            root = new Node(noName ? "Differences between A and B"
                    : "Differences: A = " + input.getFileName() + ", B = " + other.getFileName());
            boolean differs = diff(first, second, o, root);
            exit = differs || first.error != null || second.error != null ? ExitCodes.FAILURE : ExitCodes.OK;
        }
        StringBuilder text = new StringBuilder();
        root.render(text, "", true, o.ascii());
        var target = a.value("-o", "--out");
        if (target.isPresent()) {
            Files.writeString(Path.of(target.get()), text, StandardCharsets.UTF_8);
        } else {
            out.write(text.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        return exit;
    }

    // ----- the tree --------------------------------------------------------------------------------

    /** A line of the tree and its children. */
    private static final class Node {
        final String text;
        final List<Node> kids = new ArrayList<>();

        Node(String text) {
            this.text = text;
        }

        Node add(String t) {
            Node n = new Node(t);
            kids.add(n);
            return n;
        }

        void render(StringBuilder sb, String prefix, boolean root, boolean ascii) {
            if (root) {
                sb.append(text).append('\n');
            }
            for (int i = 0; i < kids.size(); i++) {
                boolean last = i == kids.size() - 1;
                Node k = kids.get(i);
                sb.append(prefix).append(ascii ? (last ? "`-- " : "|-- ") : (last ? "└─ " : "├─ "))
                        .append(k.text).append('\n');
                k.render(sb, prefix + (ascii ? (last ? "    " : "|   ") : (last ? "   " : "│  ")), false, ascii);
            }
        }
    }

    // ----- reading the file ------------------------------------------------------------------------

    /** One typed field of a record. */
    private record Field(char kind, Object value) { }

    /** One record: its number in the file, its position, its type letter and its fields after that letter. */
    private record Rec(int no, int offset, char type, List<Field> f) {
        int i(int k) {
            return k < f.size() && f.get(k).value() instanceof Integer v ? v : Integer.MIN_VALUE;
        }

        boolean has(int k) {
            return k < f.size() && f.get(k).value() instanceof Integer;
        }

        String s(int k) {
            return k < f.size() && f.get(k).value() instanceof String v ? v : null;
        }

        boolean b(int k) {
            return k < f.size() && f.get(k).value() instanceof Boolean v && v;
        }
    }

    private record Sym(int index, String name, int kind) { }

    private record Rule(int index, int head, List<Integer> body) { }

    private record Edge(int a, int b) { }

    private record Dfa(int index, boolean accepting, int accept, List<Edge> edges) { }

    private record Action(int symbol, int action, int target) { }

    private record Lalr(int index, List<Action> actions) { }

    private record Group(int index, String name, int container, int start, int end, int advance, int ending,
                         List<Integer> nesting) { }

    /** A file read as far as it could be read, with its tables decoded as far as they make sense. */
    private static final class Table {
        String header = "";
        boolean egt;
        String error;
        final List<Rec> recs = new ArrayList<>();
        final List<String[]> params = new ArrayList<>();   // egt: name, value
        String[] cgtParams;                                // name, version, author, about, case, start
        int[] counts;
        int initDfa = -1;
        int initLalr = -1;
        final Map<Integer, Sym> syms = new TreeMap<>();
        final Map<Integer, List<int[]>> sets = new TreeMap<>();
        final Map<Integer, Rule> rules = new TreeMap<>();
        final Map<Integer, Dfa> dfa = new TreeMap<>();
        final Map<Integer, Lalr> lalr = new TreeMap<>();
        final Map<Integer, Group> groups = new TreeMap<>();
        final Map<String, Integer> duplicates = new LinkedHashMap<>();

        static Table load(Path file) throws IOException {
            if (!Files.isRegularFile(file)) {
                throw new IOException("File not found: " + file);
            }
            Table t = new Table();
            t.read(Files.readAllBytes(file));
            if (!t.header.startsWith("GOLD Parser Tables")) {
                throw new IOException(file + ": not a GOLD Parser table file (header \"" + t.header + "\")");
            }
            t.decode();
            return t;
        }

        private void read(byte[] bytes) {
            ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            StringBuilder h = new StringBuilder();
            try {
                for (char c = bb.getChar(); c != 0; c = bb.getChar()) {
                    h.append(c);
                }
            } catch (RuntimeException e) {
                // not a table file; the caller rejects the header
            }
            header = h.toString();
            egt = header.endsWith("5.0");
            if (!header.startsWith("GOLD Parser Tables")) {
                return;
            }
            while (bb.hasRemaining()) {
                int offset = bb.position();
                try {
                    if ((bb.get() & 0xFF) != 'M') {
                        throw new IllegalStateException("expected record marker 'M'");
                    }
                    int count = (bb.getShort() & 0xFFFF) - 1;
                    if (count < 0 || bb.get() != 'b') {
                        throw new IllegalStateException("a record must start with a byte holding its type");
                    }
                    char type = (char) (bb.get() & 0xFF);
                    List<Field> fields = new ArrayList<>();
                    for (int k = 0; k < count; k++) {
                        int kind = bb.get() & 0xFF;
                        switch (kind) {
                            case 'E' -> fields.add(new Field('E', null));
                            case 'b' -> fields.add(new Field('b', bb.get() & 0xFF));
                            case 'B' -> fields.add(new Field('B', bb.get() != 0));
                            case 'I' -> fields.add(new Field('I', egt ? bb.getShort() & 0xFFFF : (int) bb.getShort()));
                            case 'S' -> {
                                StringBuilder sb = new StringBuilder();
                                for (char c = bb.getChar(); c != 0; c = bb.getChar()) {
                                    sb.append(c);
                                }
                                fields.add(new Field('S', sb.toString()));
                            }
                            default -> throw new IllegalStateException("unknown field type '" + (char) kind + "'");
                        }
                    }
                    recs.add(new Rec(recs.size() + 1, offset, type, fields));
                } catch (RuntimeException e) {
                    error = "record " + (recs.size() + 1) + " at byte " + offset + ": "
                            + (e instanceof java.nio.BufferUnderflowException ? "the file ends inside the record"
                            : e.getMessage());
                    return;
                }
            }
        }

        private <V> void put(Map<Integer, V> map, int index, V value, String what) {
            if (map.put(index, value) != null) {
                duplicates.merge(what + " " + index, 1, Integer::sum);
            }
        }

        private void decode() {
            for (Rec r : recs) {
                try {
                    switch (r.type()) {
                        case 'p' -> params.add(new String[] {String.valueOf(r.s(1)), String.valueOf(r.s(2))});
                        case 'P' -> cgtParams = new String[] {r.s(0), r.s(1), r.s(2), r.s(3),
                            String.valueOf(r.b(4)), String.valueOf(r.i(5))};
                        case 't', 'T' -> {
                            counts = new int[r.f().size()];
                            for (int k = 0; k < counts.length; k++) {
                                counts[k] = r.i(k);
                            }
                        }
                        case 'c' -> {
                            List<int[]> ranges = new ArrayList<>();
                            for (int k = 0; k < r.i(2); k++) {
                                ranges.add(new int[] {r.i(4 + 2 * k), r.i(5 + 2 * k)});
                            }
                            put(sets, r.i(0), ranges, "character set");
                        }
                        case 'C' -> {
                            List<int[]> ranges = new ArrayList<>();
                            String chars = r.s(1);
                            chars.codePoints().sorted().distinct().forEach(cp -> {
                                if (!ranges.isEmpty() && ranges.get(ranges.size() - 1)[1] == cp - 1) {
                                    ranges.get(ranges.size() - 1)[1] = cp;
                                } else {
                                    ranges.add(new int[] {cp, cp});
                                }
                            });
                            put(sets, r.i(0), ranges, "character set");
                        }
                        case 'S' -> put(syms, r.i(0), new Sym(r.i(0), r.s(1), r.i(2)), "symbol");
                        case 'g' -> {
                            List<Integer> nesting = new ArrayList<>();
                            for (int k = 0; k < r.i(8); k++) {
                                nesting.add(r.i(9 + k));
                            }
                            put(groups, r.i(0), new Group(r.i(0), r.s(1), r.i(2), r.i(3), r.i(4), r.i(5), r.i(6),
                                    nesting), "group");
                        }
                        case 'R' -> {
                            List<Integer> body = new ArrayList<>();
                            for (int k = 3; k < r.f().size(); k++) {
                                body.add(r.i(k));
                            }
                            put(rules, r.i(0), new Rule(r.i(0), r.i(1), body), "rule");
                        }
                        case 'I' -> {
                            initDfa = r.i(0);
                            initLalr = r.i(1);
                        }
                        case 'D' -> {
                            List<Edge> edges = new ArrayList<>();
                            for (int k = 4; k + 1 < r.f().size(); k += 3) {
                                edges.add(new Edge(r.i(k), r.i(k + 1)));
                            }
                            put(dfa, r.i(0), new Dfa(r.i(0), r.b(1), r.i(2), edges), "DFA state");
                        }
                        case 'L' -> {
                            List<Action> actions = new ArrayList<>();
                            for (int k = 2; k + 2 < r.f().size(); k += 4) {
                                actions.add(new Action(r.i(k), r.i(k + 1), r.i(k + 2)));
                            }
                            put(lalr, r.i(0), new Lalr(r.i(0), actions), "LALR state");
                        }
                        default -> { }
                    }
                } catch (RuntimeException e) {
                    // a record too short or of the wrong shape: it still appears in the tree, as malformed
                }
            }
        }
    }

    // ----- formatting ------------------------------------------------------------------------------

    private static String cp(int c) {
        if (c > 32 && c < 127 && "[]\\-".indexOf(c) < 0) {
            return String.valueOf((char) c);
        }
        return String.format(c > 0xFFFF ? "U+%06X" : "U+%04X", c);
    }

    private static String ranges(List<int[]> rs, boolean full) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < rs.size(); i++) {
            if (!full && i == SHORT_RANGES) {
                sb.append(" …(+").append(rs.size() - SHORT_RANGES).append(" more)");
                break;
            }
            int[] r = rs.get(i);
            sb.append(i == 0 ? "" : " ").append(r[0] == r[1] ? cp(r[0]) : cp(r[0]) + "-" + cp(r[1]));
        }
        return sb.append("]").toString();
    }

    private static String kind(int k) {
        return k >= 0 && k < KINDS.length ? KINDS[k] : "kind " + k;
    }

    private static String action(int a) {
        return switch (a) {
            case 1 -> "SHIFT";
            case 2 -> "REDUCE";
            case 3 -> "GOTO";
            case 4 -> "ACCEPT";
            default -> "action " + a;
        };
    }

    /** Names things the way the options ask: by name or by bare index. */
    private static final class Names {
        final Table t;
        final boolean resolve;
        final boolean full;

        Names(Table t, boolean resolve, boolean full) {
            this.t = t;
            this.resolve = resolve;
            this.full = full;
        }

        String sym(int i) {
            Sym s = t.syms.get(i);
            if (!resolve) {
                return "#" + i;
            }
            if (s == null) {
                return "#" + i + " (missing)";
            }
            return symText(s);
        }

        static String symText(Sym s) {
            String n = s.name() == null ? "?" : s.name();
            if (s.kind() == 0) {
                return n.startsWith("<") ? n : "<" + n + ">";
            }
            return n.matches("[A-Za-z_][\\w .]*") ? n : "'" + n + "'";
        }

        String set(int i, boolean shorten) {
            List<int[]> r = t.sets.get(i);
            if (!resolve) {
                return "set " + i;
            }
            return r == null ? "set " + i + " (missing)" : ranges(r, full || !shorten);
        }

        String rule(int i) {
            Rule r = t.rules.get(i);
            if (!resolve || r == null) {
                return "rule " + i + (resolve ? " (missing)" : "");
            }
            StringBuilder sb = new StringBuilder(sym(r.head())).append(" ::=");
            r.body().forEach(b -> sb.append(' ').append(sym(b)));
            return sb.toString();
        }

        String state(int i) {
            return "state " + i;
        }
    }

    // ----- records as items ------------------------------------------------------------------------

    /** A record prepared for the tree and for comparison. */
    private record Item(Sec sec, Rec rec, String key, String label, String title, List<String> lines,
                        boolean terminal, boolean nonTerminal, int state) { }

    private static Sec sectionOf(Rec r) {
        return switch (r.type()) {
            case 'p', 'P' -> Sec.PARAMS;
            case 'S' -> Sec.SYMBOLS;
            case 'g' -> Sec.GROUPS;
            case 'c', 'C' -> Sec.CHARSETS;
            case 'R' -> Sec.RULES;
            case 'D' -> Sec.DFA;
            case 'L' -> Sec.LALR;
            case 'I' -> Sec.INITIAL;
            case 't', 'T' -> Sec.SUMMARY;
            default -> Sec.OTHER;
        };
    }

    private static String plural(int n, String one) {
        return n + " " + one + (n == 1 ? "" : "s");
    }

    private Item item(Table t, Rec r, Names nm, boolean byIndex) {
        Sec sec = sectionOf(r);
        List<String> lines = new ArrayList<>();
        String key = "" + r.type();
        String label;
        String title;
        boolean term = false;
        boolean nonTerm = false;
        int state = -1;
        int index = r.i(0);
        boolean ok = true;
        try {
            switch (r.type()) {
                case 'p' -> {
                    label = "Property " + r.s(1);
                    title = "Property " + index + ": " + r.s(1) + " = " + String.valueOf(r.s(2)).replace("\n", " ");
                    lines.add("value " + String.valueOf(r.s(2)).replace("\n", " "));
                    key = byIndex ? "p" + index : "p|" + r.s(1);
                }
                case 'P' -> {
                    label = "Parameters";
                    title = "Parameters";
                    String[] n = {"Name", "Version", "Author", "About", "Case sensitive"};
                    for (int k = 0; k < 4; k++) {
                        lines.add(n[k] + ": " + r.s(k));
                    }
                    lines.add("Case sensitive: " + r.b(4));
                    lines.add("Start symbol: " + nm.sym(r.i(5)));
                }
                case 't', 'T' -> {
                    label = "Table counts";
                    title = "Table counts";
                    String[] n = {"symbols", "character sets", "rules", "DFA states", "LALR states", "groups"};
                    for (int k = 0; k < r.f().size() && k < n.length; k++) {
                        lines.add(n[k] + ": " + r.i(k));
                    }
                }
                case 'c', 'C' -> {
                    List<int[]> rs = t.sets.get(index);
                    String text = rs == null ? "?" : ranges(rs, true);
                    label = "Character set " + text;
                    title = "Character set " + index + ": " + (rs == null ? "?" : ranges(rs, nm.full));
                    if (byIndex) {
                        key = "c" + index;
                        lines.add(text);
                    } else {
                        key = "c|" + text;
                        lines.add("index " + index);
                    }
                }
                case 'S' -> {
                    Sym s = t.syms.get(index);
                    int k = r.i(2);
                    term = k != 0 && k != 3 && k != 7;
                    nonTerm = k == 0;
                    String shown = Names.symText(new Sym(index, r.s(1), k));
                    label = "Symbol " + kind(k) + " " + shown;
                    title = "Symbol " + index + ": " + kind(k) + " " + shown;
                    if (nonTerm) {
                        int n = (int) t.rules.values().stream().filter(x -> x.head() == index).count();
                        title += " (" + plural(n, "rule") + ")";
                        lines.add("rules " + n);
                    }
                    key = byIndex ? "S" + index : "S|" + k + "|" + r.s(1);
                    if (!byIndex) {
                        lines.add(0, "index " + index);
                    } else {
                        lines.add(0, "name " + r.s(1) + ", " + kind(k));
                    }
                    if (s == null) {
                        ok = false;
                    }
                }
                case 'g' -> {
                    label = "Group " + r.s(1);
                    title = "Group " + index + ": " + r.s(1);
                    lines.add("container " + nm.sym(r.i(2)));
                    lines.add("start " + nm.sym(r.i(3)));
                    lines.add("end " + nm.sym(r.i(4)));
                    lines.add("advance " + (r.i(5) == 0 ? "token" : "character"));
                    lines.add("ending " + (r.i(6) == 0 ? "open" : "closed"));
                    List<String> nest = new ArrayList<>();
                    for (int k = 0; k < r.i(8); k++) {
                        nest.add(nm.t.groups.containsKey(r.i(9 + k)) && nm.resolve
                                ? nm.t.groups.get(r.i(9 + k)).name() : "group " + r.i(9 + k));
                    }
                    lines.add("nesting " + (nest.isEmpty() ? "none" : String.join(", ", nest)));
                    key = byIndex ? "g" + index : "g|" + r.s(1);
                    if (!byIndex) {
                        lines.add(0, "index " + index);
                    }
                }
                case 'R' -> {
                    String text = nm.rule(index);
                    label = "Rule " + text;
                    title = "Rule " + index + ": " + text.replaceFirst("^", "");
                    key = byIndex ? "R" + index : "R|" + text;
                    lines.add(byIndex ? text : "index " + index);
                }
                case 'I' -> {
                    label = "Initial states";
                    title = "Initial states: DFA " + r.i(0) + ", LALR " + r.i(1);
                    lines.add("DFA " + r.i(0));
                    lines.add("LALR " + r.i(1));
                }
                case 'D' -> {
                    Dfa d = t.dfa.get(index);
                    state = index;
                    label = "DFA state " + index;
                    title = label + (r.b(1) ? " accepts " + nm.sym(r.i(2)) : "")
                            + (index == t.initDfa ? " (initial)" : "");
                    if (r.b(1)) {
                        lines.add("accepts " + nm.sym(r.i(2)));
                    }
                    if (d != null) {
                        for (Edge e : d.edges()) {
                            lines.add(nm.set(e.a(), true) + " -> " + nm.state(e.b()));
                        }
                    }
                    key = "D" + index;
                }
                case 'L' -> {
                    Lalr l = t.lalr.get(index);
                    state = index;
                    label = "LALR state " + index;
                    title = label + (index == t.initLalr ? " (initial)" : "");
                    if (l != null) {
                        for (Action a : l.actions()) {
                            String what = switch (a.action()) {
                                case 1 -> "SHIFT " + nm.state(a.target());
                                case 2 -> "REDUCE " + nm.rule(a.target());
                                case 3 -> "GOTO " + nm.state(a.target());
                                case 4 -> "ACCEPT";
                                default -> action(a.action()) + " " + a.target();
                            };
                            lines.add(nm.sym(a.symbol()) + "  " + what);
                        }
                    }
                    key = "L" + index;
                }
                default -> {
                    label = "Record '" + r.type() + "'";
                    title = "Unknown record '" + r.type() + "' (" + plural(r.f().size(), "field") + ")";
                    key = "?" + r.no();
                }
            }
        } catch (RuntimeException e) {
            ok = false;
            label = "Record " + r.no() + " '" + r.type() + "'";
            title = "Malformed record '" + r.type() + "' (" + plural(r.f().size(), "field") + ")";
            key = "!" + r.no();
            lines.clear();
        }
        if (!ok && !title.startsWith("Malformed")) {
            title += " (malformed)";
        }
        return new Item(sec, r, key, label, title, lines, term, nonTerm, state);
    }

    private boolean wanted(Item it, Opts o) {
        if (o.everything()) {
            return o.state() < 0 || it.state() < 0 || it.state() == o.state()
                    || (it.sec() != Sec.DFA && it.sec() != Sec.LALR);
        }
        boolean stateOk = o.state() < 0 || it.state() == o.state();
        return switch (it.sec()) {
            case SUMMARY -> o.summary();
            case PARAMS -> o.p();
            case SYMBOLS -> o.s() || (o.t() && it.terminal()) || (o.n() && it.nonTerminal());
            case GROUPS -> o.g();
            case CHARSETS -> o.d() && o.state() < 0;
            case RULES -> o.r();
            case DFA -> o.d() && stateOk;
            case LALR -> o.l() && stateOk;
            case INITIAL -> o.d() || o.l();
            case OTHER -> false;
        };
    }

    private static String sectionTitle(Sec s) {
        return switch (s) {
            case SUMMARY -> "Table counts";
            case PARAMS -> "Parameters / properties";
            case SYMBOLS -> "Symbols";
            case GROUPS -> "Lexical groups";
            case CHARSETS -> "Character sets";
            case RULES -> "Rules";
            case DFA -> "DFA states";
            case LALR -> "LALR states";
            case INITIAL -> "Initial states";
            case OTHER -> "Other records";
        };
    }

    /** Builds the tree of one file. */
    private final class Tree {
        final Table t;
        final Opts o;
        final Names nm;

        Tree(Table t, Opts o) {
            this.t = t;
            this.o = o;
            this.nm = new Names(t, o.resolve(), o.full());
        }

        void fill(Node root) {
            if (o.nothingSelected() || o.summary()) {
                summary(root);
            }
            List<Item> items = new ArrayList<>();
            for (Rec r : t.recs) {
                Item it = item(t, r, nm, false);
                if (wanted(it, o)) {
                    items.add(it);
                }
            }
            if (o.group()) {
                for (Sec s : Sec.values()) {
                    List<Item> mine = items.stream().filter(i -> i.sec() == s).toList();
                    if (!mine.isEmpty()) {
                        Node n = root.add(sectionTitle(s) + " (" + mine.size() + ")");
                        mine.forEach(i -> record(n, i));
                    }
                }
            } else {
                items.forEach(i -> record(root, i));
            }
            if (o.everything() || o.f()) {
                flags(root);
            }
            if (o.everything() || o.c()) {
                check(root);
            }
            if (t.error != null) {
                root.add("!! parsing stopped: " + t.error);
            }
        }

        void record(Node parent, Item it) {
            Node n = parent.add(it.title());
            it.lines().forEach(n::add);
            if (o.raw()) {
                Node raw = n.add("raw '" + it.rec().type() + "' at byte " + it.rec().offset() + " ("
                        + plural(it.rec().f().size(), "field") + ")");
                for (int k = 0; k < it.rec().f().size(); k++) {
                    Field f = it.rec().f().get(k);
                    raw.add("[" + k + "] " + f.kind() + " " + switch (f.kind()) {
                        case 'E' -> "(empty)";
                        case 'S' -> "\"" + f.value() + "\"";
                        default -> String.valueOf(f.value());
                    });
                }
            }
        }

        void summary(Node root) {
            Node n = root.add("Summary");
            n.add("Header: " + t.header + (t.egt ? " (EGT)" : " (CGT)"));
            n.add("Records read: " + t.recs.size());
            Node counts = n.add("Tables");
            if (t.egt) {
                counts.add("Properties: " + t.params.size());
            }
            Map<Integer, Integer> perKind = new TreeMap<>();
            t.syms.values().forEach(s -> perKind.merge(s.kind(), 1, Integer::sum));
            Node syms = counts.add("Symbols: " + t.syms.size());
            perKind.forEach((k, c) -> syms.add(kind(k) + ": " + c));
            counts.add("Character sets: " + t.sets.size());
            counts.add("Rules: " + t.rules.size());
            counts.add("DFA states: " + t.dfa.size());
            counts.add("LALR states: " + t.lalr.size());
            if (t.egt) {
                counts.add("Groups: " + t.groups.size());
            }
            if (t.counts != null) {
                int[] actual = {t.syms.size(), t.sets.size(), t.rules.size(), t.dfa.size(), t.lalr.size(),
                    t.groups.size()};
                String[] names = {"symbols", "character sets", "rules", "DFA states", "LALR states", "groups"};
                for (int k = 0; k < t.counts.length && k < 6; k++) {
                    if (t.counts[k] != actual[k]) {
                        n.add("Count mismatch: the table-count record says " + t.counts[k] + " " + names[k]
                                + ", the file has " + actual[k]);
                    }
                }
            }
            n.add(t.error == null ? "Parsing: complete" : "Parsing: stopped early");
        }

        void flags(Node root) {
            Node n = root.add("Flags (derived from the tables)");
            Node lex = n.add("Single-lexeme terminals");
            Map<Integer, Integer> inDegree = new HashMap<>();
            t.dfa.values().forEach(d -> d.edges().forEach(e -> inDegree.merge(e.b(), 1, Integer::sum)));
            Map<Integer, Integer> parent = new HashMap<>();
            Map<Integer, Integer> viaSet = new HashMap<>();
            int start = t.initDfa >= 0 ? t.initDfa : 0;
            ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(start));
            parent.put(start, -1);
            while (!queue.isEmpty()) {
                Dfa d = t.dfa.get(queue.poll());
                if (d == null) {
                    continue;
                }
                for (Edge e : d.edges()) {
                    if (parent.putIfAbsent(e.b(), d.index()) == null) {
                        viaSet.put(e.b(), e.a());
                        queue.add(e.b());
                    }
                }
            }
            int found = 0;
            for (Sym s : t.syms.values()) {
                List<Dfa> accepting = t.dfa.values().stream()
                        .filter(d -> d.accepting() && d.accept() == s.index()).toList();
                if (accepting.size() != 1 || !accepting.get(0).edges().isEmpty()
                        || !parent.containsKey(accepting.get(0).index())) {
                    continue;
                }
                StringBuilder text = new StringBuilder();
                boolean single = true;
                for (int st = accepting.get(0).index(); st != start && single; st = parent.get(st)) {
                    List<int[]> rs = t.sets.get(viaSet.get(st));
                    long size = rs == null ? 0 : rs.stream().mapToLong(r -> r[1] - r[0] + 1).sum();
                    boolean casePair = size == 2 && rs.size() == 2 && Character.toLowerCase(rs.get(0)[0])
                            == Character.toLowerCase(rs.get(1)[0]);
                    single = inDegree.getOrDefault(st, 0) == 1 && (size == 1 || casePair);
                    if (single) {
                        text.insert(0, new String(Character.toChars(rs.get(rs.size() - 1)[0])));
                    }
                }
                if (single && text.length() > 0) {
                    lex.add(nm.sym(s.index()) + " matches only \"" + text + "\"");
                    found++;
                }
            }
            if (found == 0) {
                lex.add("(none)");
            }
            Node rules = n.add("Rule simplification flags");
            int flagged = 0;
            for (Rule r : t.rules.values()) {
                List<String> fl = new ArrayList<>();
                if (r.body().isEmpty()) {
                    fl.add("EMPTY");
                } else if (r.body().size() == 1 && t.syms.containsKey(r.body().get(0))
                        && t.syms.get(r.body().get(0)).kind() == 0) {
                    fl.add("TRIMMABLE (a single nonterminal)");
                }
                if (!r.body().isEmpty() && r.body().get(0) == r.head()) {
                    fl.add("LEFT-RECURSIVE");
                }
                if (r.body().size() > 1 && r.body().get(r.body().size() - 1) == r.head()) {
                    fl.add("RIGHT-RECURSIVE");
                }
                if (!fl.isEmpty()) {
                    rules.add("Rule " + r.index() + ": " + String.join(", ", fl) + "  " + nm.rule(r.index()));
                    flagged++;
                }
            }
            if (flagged == 0) {
                rules.add("(none)");
            }
        }

        void check(Node root) {
            Map<String, List<String>> found = new LinkedHashMap<>();
            if (t.error != null) {
                found.computeIfAbsent("File", k -> new ArrayList<>()).add("parsing stopped: " + t.error);
            }
            if (!t.header.equals("GOLD Parser Tables/v1.0") && !t.header.equals("GOLD Parser Tables/v5.0")
                    && !t.header.equals("GOLD Parser Tables/5.0")) {
                found.computeIfAbsent("File", k -> new ArrayList<>()).add("unknown header \"" + t.header + "\"");
            }
            t.duplicates.forEach((k, v) -> found.computeIfAbsent("Duplicate index", x -> new ArrayList<>())
                    .add(k + " appears " + (v + 1) + " times"));
            for (Rec r : t.recs) {
                if (item(t, r, nm, false).title().startsWith("Malformed")) {
                    found.computeIfAbsent("Malformed record", k -> new ArrayList<>())
                            .add("record " + r.no() + " '" + r.type() + "' at byte " + r.offset());
                }
            }
            long eof = t.syms.values().stream().filter(s -> s.kind() == 3).count();
            long error = t.syms.values().stream().filter(s -> s.kind() == 7).count();
            if (eof != 1) {
                found.computeIfAbsent("Symbols", k -> new ArrayList<>()).add("expected one EOF symbol, found " + eof);
            }
            if (error != 1) {
                found.computeIfAbsent("Symbols", k -> new ArrayList<>())
                        .add("expected one Error symbol, found " + error);
            }
            if (t.counts != null) {
                int[] actual = {t.syms.size(), t.sets.size(), t.rules.size(), t.dfa.size(), t.lalr.size(),
                    t.groups.size()};
                String[] names = {"symbols", "character sets", "rules", "DFA states", "LALR states", "groups"};
                for (int k = 0; k < t.counts.length && k < 6; k++) {
                    if (t.counts[k] != actual[k]) {
                        found.computeIfAbsent("Table counts", x -> new ArrayList<>());
                        found.get("Table counts").add(names[k] + ": declared " + t.counts[k] + ", present "
                                + actual[k]);
                    }
                    int declared = t.counts[k];
                    String what = names[k];
                    Map<Integer, ?> table = switch (k) {
                        case 0 -> t.syms;
                        case 1 -> t.sets;
                        case 2 -> t.rules;
                        case 3 -> t.dfa;
                        case 4 -> t.lalr;
                        default -> t.groups;
                    };
                    table.keySet().stream().filter(i -> i < 0 || i >= declared).forEach(i ->
                            found.computeIfAbsent("Index out of range", x -> new ArrayList<>())
                                    .add(what + " index " + i + " is not below the declared " + declared));
                }
            }
            if (!t.dfa.containsKey(t.initDfa) && !t.dfa.isEmpty()) {
                found.computeIfAbsent("Dangling index", x -> new ArrayList<>())
                        .add("initial DFA state " + t.initDfa + " does not exist");
            }
            if (!t.lalr.containsKey(t.initLalr) && !t.lalr.isEmpty()) {
                found.computeIfAbsent("Dangling index", x -> new ArrayList<>())
                        .add("initial LALR state " + t.initLalr + " does not exist");
            }
            if (t.cgtParams != null && !t.syms.containsKey(Integer.parseInt(t.cgtParams[5]))) {
                found.computeIfAbsent("Dangling index", x -> new ArrayList<>())
                        .add("start symbol " + t.cgtParams[5] + " does not exist");
            }
            for (Rule r : t.rules.values()) {
                if (!t.syms.containsKey(r.head())) {
                    dangling(found, "rule " + r.index() + " head", "symbol", r.head());
                } else if (t.syms.get(r.head()).kind() != 0) {
                    found.computeIfAbsent("Wrong kind", x -> new ArrayList<>())
                            .add("rule " + r.index() + " has a head that is not a nonterminal");
                }
                r.body().stream().filter(b -> !t.syms.containsKey(b))
                        .forEach(b -> dangling(found, "rule " + r.index() + " body", "symbol", b));
            }
            for (Dfa d : t.dfa.values()) {
                if (d.accepting() && !t.syms.containsKey(d.accept())) {
                    dangling(found, "DFA state " + d.index() + " accept", "symbol", d.accept());
                }
                for (Edge e : d.edges()) {
                    if (!t.sets.containsKey(e.a())) {
                        dangling(found, "DFA state " + d.index() + " edge", "character set", e.a());
                    }
                    if (!t.dfa.containsKey(e.b())) {
                        dangling(found, "DFA state " + d.index() + " edge", "DFA state", e.b());
                    }
                }
            }
            for (Lalr l : t.lalr.values()) {
                for (Action a : l.actions()) {
                    if (!t.syms.containsKey(a.symbol())) {
                        dangling(found, "LALR state " + l.index() + " action", "symbol", a.symbol());
                    }
                    if ((a.action() == 1 || a.action() == 3) && !t.lalr.containsKey(a.target())) {
                        dangling(found, "LALR state " + l.index() + " " + action(a.action()), "LALR state",
                                a.target());
                    } else if (a.action() == 2 && !t.rules.containsKey(a.target())) {
                        dangling(found, "LALR state " + l.index() + " REDUCE", "rule", a.target());
                    } else if (a.action() < 1 || a.action() > 4) {
                        found.computeIfAbsent("Unknown action", x -> new ArrayList<>())
                                .add("LALR state " + l.index() + " has action " + a.action());
                    }
                }
            }
            for (Group g : t.groups.values()) {
                for (int s : new int[] {g.container(), g.start(), g.end()}) {
                    if (!t.syms.containsKey(s)) {
                        dangling(found, "group " + g.index(), "symbol", s);
                    }
                }
                g.nesting().stream().filter(x -> !t.groups.containsKey(x))
                        .forEach(x -> dangling(found, "group " + g.index() + " nesting", "group", x));
            }
            Node n = root.add("Integrity check");
            if (found.isEmpty()) {
                n.add("no problems found");
                return;
            }
            found.forEach((kind, list) -> {
                Node k = n.add(kind + " (" + list.size() + ")");
                int limit = o.checkAll() ? list.size() : Math.min(CHECK_LIMIT, list.size());
                list.subList(0, limit).forEach(k::add);
                if (limit < list.size()) {
                    k.add("… and " + (list.size() - limit) + " more (use --check-all)");
                }
            });
        }

        void dangling(Map<String, List<String>> found, String where, String what, int index) {
            found.computeIfAbsent("Dangling index", x -> new ArrayList<>())
                    .add(where + " refers to " + what + " " + index + ", which does not exist");
        }
    }

    // ----- comparison ------------------------------------------------------------------------------

    private boolean diff(Table a, Table b, Opts o, Node root) {
        Map<Sec, Map<String, Item>> left = items(a, o);
        Map<Sec, Map<String, Item>> right = items(b, o);
        boolean differs = false;
        for (Sec s : Sec.values()) {
            Map<String, Item> l = left.getOrDefault(s, Map.of());
            Map<String, Item> r = right.getOrDefault(s, Map.of());
            Node n = new Node(sectionTitle(s));
            for (Map.Entry<String, Item> e : l.entrySet()) {
                Item x = e.getValue();
                Item y = r.get(e.getKey());
                if (y == null) {
                    n.add("[-] " + x.label());
                } else {
                    List<String> la = new ArrayList<>(x.lines());
                    List<String> lb = new ArrayList<>(y.lines());
                    List<String> onlyA = new ArrayList<>(la);
                    List<String> onlyB = new ArrayList<>(lb);
                    la.forEach(onlyB::remove);
                    lb.forEach(onlyA::remove);
                    if (!x.label().equals(y.label()) && onlyA.isEmpty() && onlyB.isEmpty()) {
                        onlyA.add(x.label());
                        onlyB.add(y.label());
                    }
                    if (!onlyA.isEmpty() || !onlyB.isEmpty()) {
                        Node d = n.add("[~] " + x.label());
                        onlyA.forEach(line -> d.add("- " + line));
                        onlyB.forEach(line -> d.add("+ " + line));
                    }
                }
            }
            for (Map.Entry<String, Item> e : r.entrySet()) {
                if (!l.containsKey(e.getKey())) {
                    n.add("[+] " + e.getValue().label());
                }
            }
            if (!n.kids.isEmpty()) {
                root.kids.add(n);
                differs = true;
            }
        }
        if (a.error != null) {
            root.add("!! A stopped parsing: " + a.error);
        }
        if (b.error != null) {
            root.add("!! B stopped parsing: " + b.error);
        }
        if (!differs && a.error == null && b.error == null) {
            root.add("no differences");
        }
        return differs;
    }

    private Map<Sec, Map<String, Item>> items(Table t, Opts o) {
        Names nm = new Names(t, o.resolve(), true);
        Map<Sec, Map<String, Item>> result = new LinkedHashMap<>();
        for (Rec r : t.recs) {
            Item it = item(t, r, nm, o.diffIndex());
            if (!wanted(it, o) || it.sec() == Sec.OTHER) {
                continue;
            }
            Map<String, Item> m = result.computeIfAbsent(it.sec(), k -> new LinkedHashMap<>());
            String key = it.key();
            for (int n = 2; m.containsKey(key); n++) {
                key = it.key() + "#" + n;   // a name that occurs twice is matched in order of appearance
            }
            m.put(key, it);
        }
        return result;
    }
}
