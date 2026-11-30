package com.goldparser.format;

import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaScanner;
import com.goldparser.grammar.MetaToken;
import com.goldparser.grammar.MetaToken.Kind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Formats GOLD grammar source. Only white space changes: tokens and comments are kept, and a definition that the
 * formatter does not understand (a lexical error, a block comment in the middle of it, a rule with something other
 * than symbols and {@code |}) is copied as it is.
 *
 * <p>Style: the {@code =}, {@code @=} and {@code ::=} of neighbouring definitions (no blank line or comment between
 * them, and both rules or both not) line up, with the operators right-aligned; continuation lines of a rule start with {@code |} under the operator;
 * the tokens of a rule are separated by one space; trailing comments of neighbouring lines line up; at most one blank
 * line in a row; one line break at the end of the file; no trailing white space.
 *
 * <p>As a safety net the result is compared with the input: if its tokens or its non-white-space characters differ
 * (a bug), the input is returned with only its line breaks changed.
 */
public final class GrammarFormatter {
    private GrammarFormatter() { }

    /** @return {@code "\r\n"} if the text's first line break is one, otherwise {@code "\n"} */
    public static String detectEol(String text) {
        int lf = text.indexOf('\n');
        return lf > 0 && text.charAt(lf - 1) == '\r' ? "\r\n" : "\n";
    }

    /**
     * @param text a grammar (any line break style)
     * @param eol  the line break to use in the result, {@code "\n"} or {@code "\r\n"}
     * @return the formatted grammar
     */
    public static String format(String text, String eol) {
        String src = text.replace("\r\n", "\n").replace('\r', '\n');
        String formatted;
        try {
            formatted = new Run(src).format();
            if (formatted != null && !equivalent(src, formatted)) {
                formatted = null;
            }
        } catch (RuntimeException e) {
            formatted = null;
        }
        return (formatted == null ? src : formatted).replace("\n", eol);
    }

    private static boolean equivalent(String a, String b) {
        if (!a.replaceAll("\\s", "").equals(b.replaceAll("\\s", ""))) {
            return false;
        }
        List<MetaToken> ta = MetaScanner.scan(a).tokens();
        List<MetaToken> tb = MetaScanner.scan(b).tokens();
        if (ta.size() != tb.size()) {
            return false;
        }
        for (int i = 0; i < ta.size(); i++) {
            if (ta.get(i).kind() != tb.get(i).kind() || !ta.get(i).text().equals(tb.get(i).text())) {
                return false;
            }
        }
        return true;
    }

    // ----- the work -------------------------------------------------------------------------------------------

    private enum Type { BLANK, COMMENT, BLOCK, CODE }

    /** An output line; only real blank lines are collapsed. */
    private record Out(String text, boolean blank) { }

    /** Consecutive lines forming one definition (code lines, plus the comment and blank lines between them). */
    private static final class Def {
        final List<Integer> lines = new ArrayList<>();
        boolean verbatim;
    }

    /** What stands between definitions, or a line the formatter cannot place: copied as it is or tidied. */
    private record Loose(int line, boolean orphan) { }

    private static final class Run {
        final String src;
        final List<MetaToken> toks;
        final String[] lines;
        final int[] lineStart;
        final int[] firstTok;
        final int[] lastTok;
        final boolean[] blockTouch;
        final boolean[] error;
        final int[] lineComment;

        Run(String src) {
            this.src = src;
            MetaScanner.Result r = MetaScanner.scan(src);
            this.toks = r.tokens();
            String[] split = src.isEmpty() ? new String[0] : src.split("\n", -1);
            if (split.length > 0 && src.endsWith("\n")) {
                split = Arrays.copyOf(split, split.length - 1);
            }
            this.lines = split;
            int n = lines.length;
            lineStart = new int[n + 1];
            for (int i = 0, off = 0; i < n; i++) {
                lineStart[i] = off;
                off += lines[i].length() + 1;
            }
            lineStart[n] = src.length() + 1;
            firstTok = new int[n];
            lastTok = new int[n];
            Arrays.fill(firstTok, -1);
            Arrays.fill(lastTok, -1);
            blockTouch = new boolean[n];
            error = new boolean[n];
            lineComment = new int[n];
            Arrays.fill(lineComment, -1);
            for (int t = 0; t < toks.size(); t++) {
                int l = toks.get(t).start().line() - 1;
                if (firstTok[l] < 0) {
                    firstTok[l] = t;
                }
                lastTok[l] = t;
            }
            for (GrammarSyntaxException.Problem p : r.problems()) {
                if (p.message().startsWith("Unterminated block comment")) {
                    throw new IllegalStateException("unterminated block comment");
                }
                if (p.start() != null && p.start().line() - 1 < n) {
                    error[p.start().line() - 1] = true;
                }
            }
            int pos = 0;
            for (int t = 0; t <= toks.size(); t++) {
                int gapEnd = t < toks.size() ? toks.get(t).start().offset() : src.length();
                scanGap(pos, gapEnd);
                if (t < toks.size()) {
                    pos = toks.get(t).end().offset();
                }
            }
        }

        int lineOf(int offset) {
            int lo = 0;
            int hi = lines.length - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                if (lineStart[mid] <= offset) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            return lo;
        }

        /** Finds the comments (and stray text) between tokens. */
        void scanGap(int from, int to) {
            int i = from;
            while (i < to) {
                char c = src.charAt(i);
                if (Character.isWhitespace(c)) {
                    i++;
                } else if (c == '!' && i + 1 < src.length() && src.charAt(i + 1) == '*') {
                    int depth = 1;
                    int j = i + 2;
                    while (j < src.length() && depth > 0) {
                        if (src.startsWith("!*", j)) {
                            depth++;
                            j += 2;
                        } else if (src.startsWith("*!", j)) {
                            depth--;
                            j += 2;
                        } else {
                            j++;
                        }
                    }
                    for (int l = lineOf(i); l <= lineOf(Math.max(i, j - 1)); l++) {
                        blockTouch[l] = true;
                    }
                    i = j;
                } else if (c == '!') {
                    int l = lineOf(i);
                    lineComment[l] = i;
                    i = lineStart[l] + lines[l].length();
                } else {
                    int l = lineOf(i);
                    error[l] = true;
                    i = lineStart[l] + lines[l].length();
                }
            }
        }

        Type type(int l) {
            if (error[l] || firstTok[l] >= 0) {
                return Type.CODE;
            }
            if (blockTouch[l]) {
                return Type.BLOCK;
            }
            return lineComment[l] >= 0 ? Type.COMMENT : Type.BLANK;
        }

        /** The parser's rule for where a definition starts. */
        boolean statementStart(int j) {
            MetaToken t = toks.get(j);
            if (!t.firstOnLine()) {
                return false;
            }
            MetaToken next = j + 1 < toks.size() ? toks.get(j + 1) : null;
            return switch (t.kind()) {
                case QUOTED, SETREF -> next != null && next.isOp("=");
                case NONTERM -> next != null && next.isOp("::=");
                case IDENT -> {
                    int k = j;
                    while (k < toks.size() && toks.get(k).kind() == Kind.IDENT && toks.get(k).line() == t.line()) {
                        k++;
                    }
                    yield k < toks.size() && toks.get(k).line() == t.line()
                            && (toks.get(k).isOp("=") || toks.get(k).isOp("@="));
                }
                default -> false;
            };
        }

        String raw(MetaToken t) {
            return src.substring(t.start().offset(), t.end().offset());
        }

        // ----- grouping into definitions and loose lines ---------------------------------------------------------

        String format() {
            List<Object> items = new ArrayList<>();   // Def or Loose
            List<Integer> gap = new ArrayList<>();
            Def cur = null;
            for (int l = 0; l < lines.length; l++) {
                if (type(l) != Type.CODE) {
                    gap.add(l);
                    continue;
                }
                boolean start = firstTok[l] >= 0 && statementStart(firstTok[l]);
                if (start) {
                    gap.forEach(g -> items.add(new Loose(g, false)));
                    gap.clear();
                    cur = new Def();
                    items.add(cur);
                    cur.lines.add(l);
                } else if (cur != null) {
                    cur.lines.addAll(gap);
                    gap.clear();
                    cur.lines.add(l);
                } else {
                    gap.forEach(g -> items.add(new Loose(g, false)));
                    gap.clear();
                    items.add(new Loose(l, true));
                }
            }
            gap.forEach(g -> items.add(new Loose(g, false)));
            for (Object it : items) {
                if (it instanceof Def d) {
                    d.verbatim = d.lines.stream().anyMatch(this::untouchable);
                }
            }
            return render(items);
        }

        /** A line inside a definition that makes the whole definition be copied as it is. */
        boolean untouchable(int l) {
            Type t = type(l);
            return error[l] || t == Type.BLOCK || (t == Type.CODE && blockTouch[l]);
        }

        // ----- rendering ------------------------------------------------------------------------------------------

        String render(List<Object> items) {
            List<Out> out = new ArrayList<>();
            int i = 0;
            while (i < items.size()) {
                Object it = items.get(i);
                if (it instanceof Loose lo) {
                    out.add(loose(lo));
                    i++;
                } else if (((Def) it).verbatim) {
                    for (int l : ((Def) it).lines) {
                        out.add(new Out(lines[l], false));
                    }
                    i++;
                } else {
                    List<Parsed> group = new ArrayList<>();
                    int j = i;
                    while (j < items.size() && items.get(j) instanceof Def d && !d.verbatim) {
                        Parsed p = parse(d);
                        if (p == null) {
                            d.verbatim = true;
                            break;
                        }
                        if (!group.isEmpty() && group.get(0).rule != p.rule) {
                            break;   // rules and other definitions are aligned separately
                        }
                        group.add(p);
                        j++;
                    }
                    if (group.isEmpty()) {
                        continue;   // the first definition turned out to be verbatim: handled on the next pass
                    }
                    layout(group, out);
                    i = j;
                }
            }
            int from = 0;
            while (from < out.size() && out.get(from).blank()) {
                from++;
            }
            int to = out.size();
            while (to > from && out.get(to - 1).blank()) {
                to--;
            }
            StringBuilder sb = new StringBuilder();
            boolean previousBlank = false;
            for (int k = from; k < to; k++) {
                Out o = out.get(k);
                if (o.blank() && previousBlank) {
                    continue;
                }
                previousBlank = o.blank();
                sb.append(o.text()).append('\n');
            }
            return sb.toString();
        }

        Out loose(Loose lo) {
            String line = lines[lo.line()];
            if (lo.orphan()) {
                return new Out(line, false);
            }
            return switch (type(lo.line())) {
                case BLANK -> new Out("", true);
                case COMMENT -> new Out(line.strip(), false);
                default -> new Out(line.stripTrailing(), false);
            };
        }

        // ----- parsing a definition ---------------------------------------------------------------------------------

        /** One output line of a definition before layout. */
        private static final class Ln {
            String kind;          // "first", "cont", "pipe", "comment", "blank"
            String content = "";  // text without the trailing comment
            String comment;       // trailing comment, or null
            int origIndent;       // for lines that keep their indentation (shifted)
        }

        private static final class Parsed {
            boolean rule;
            String name;
            String op;
            int origBodyCol;
            final List<Ln> lines = new ArrayList<>();
        }

        Parsed parse(Def d) {
            int l0 = d.lines.get(0);
            int t0 = firstTok[l0];
            MetaToken head = toks.get(t0);
            Parsed p = new Parsed();
            int opIdx;
            switch (head.kind()) {
                case NONTERM -> {
                    p.rule = true;
                    opIdx = t0 + 1;
                    p.name = raw(head);
                }
                case QUOTED, SETREF -> {
                    opIdx = t0 + 1;
                    p.name = raw(head);
                }
                case IDENT -> {
                    int k = t0;
                    List<String> words = new ArrayList<>();
                    while (k < toks.size() && toks.get(k).kind() == Kind.IDENT && toks.get(k).line() == head.line()) {
                        words.add(raw(toks.get(k)));
                        k++;
                    }
                    opIdx = k;
                    p.name = String.join(" ", words);
                }
                default -> {
                    return null;
                }
            }
            if (opIdx >= toks.size() || toks.get(opIdx).line() != head.line() || toks.get(opIdx).kind() != Kind.OP) {
                return null;
            }
            MetaToken op = toks.get(opIdx);
            p.op = op.text();
            for (int idx = 0; idx < d.lines.size(); idx++) {
                int l = d.lines.get(idx);
                Type ty = type(l);
                Ln ln = new Ln();
                if (ty == Type.BLANK) {
                    ln.kind = "blank";
                } else if (ty == Type.COMMENT) {
                    ln.kind = "comment";
                    ln.content = lines[l].strip();
                    ln.origIndent = lines[l].length() - lines[l].stripLeading().length();
                } else {
                    int from = idx == 0 ? opIdx + 1 : firstTok[l];
                    int to = lastTok[l];
                    ln.kind = idx == 0 ? "first" : "cont";
                    if (lineComment[l] >= 0) {
                        ln.comment = src.substring(lineComment[l], lineStart[l] + lines[l].length()).stripTrailing();
                    }
                    if (p.rule) {
                        List<String> words = new ArrayList<>();
                        for (int k = from; k <= to && from >= 0; k++) {
                            MetaToken t = toks.get(k);
                            if (t.kind() == Kind.OP && !t.isOp("|")) {
                                return null;
                            }
                            if (t.kind() != Kind.NONTERM && t.kind() != Kind.STRING && t.kind() != Kind.IDENT
                                    && t.kind() != Kind.OP) {
                                return null;
                            }
                            words.add(raw(t));
                        }
                        if (idx > 0 && !words.isEmpty() && words.get(0).equals("|")) {
                            ln.kind = "pipe";
                            words.remove(0);
                        }
                        ln.content = String.join(" ", words);
                    } else if (idx == 0) {
                        ln.content = from <= to ? src.substring(op.end().offset(), toks.get(to).end().offset()).strip()
                                : "";
                        p.origBodyCol = from <= to ? toks.get(from).start().column() - 1 : op.end().column();
                    } else {
                        ln.content = src.substring(toks.get(from).start().offset(), toks.get(to).end().offset());
                        ln.origIndent = toks.get(from).start().column() - 1;
                    }
                }
                p.lines.add(ln);
            }
            return p;
        }

        // ----- layout of a group of neighbouring definitions ------------------------------------------------------

        void layout(List<Parsed> group, List<Out> out) {
            int nameWidth = group.stream().mapToInt(p -> p.name.length()).max().orElse(0);
            int opWidth = group.stream().mapToInt(p -> p.op.length()).max().orElse(1);
            int opEnd = nameWidth + 1 + opWidth;
            int bodyCol = opEnd + 1;
            int pipeCol = opEnd - 2;
            List<String[]> rendered = new ArrayList<>();   // {text, comment, kindMarker}
            for (Parsed p : group) {
                int delta = bodyCol - p.origBodyCol;
                for (Ln ln : p.lines) {
                    String text;
                    switch (ln.kind) {
                        case "blank" -> {
                            rendered.add(new String[] {"", null, "blank"});
                            continue;
                        }
                        case "first" -> text = p.name + " ".repeat(nameWidth - p.name.length() + 1
                                + opWidth - p.op.length()) + p.op + (ln.content.isEmpty() ? "" : " " + ln.content);
                        case "pipe" -> text = " ".repeat(pipeCol) + "|" + (ln.content.isEmpty() ? "" : "  " + ln.content);
                        case "comment" -> text = " ".repeat(p.rule ? pipeCol : Math.max(0, ln.origIndent + delta))
                                + ln.content;
                        default -> text = p.rule ? " ".repeat(bodyCol) + ln.content
                                : " ".repeat(Math.max(0, ln.origIndent + delta)) + ln.content;
                    }
                    rendered.add(new String[] {text, ln.comment, "code"});
                }
            }
            int commentCol = rendered.stream().filter(r -> r[1] != null).mapToInt(r -> r[0].length()).max().orElse(0) + 2;
            for (String[] r : rendered) {
                if (r[2].equals("blank")) {
                    out.add(new Out("", true));
                } else if (r[1] == null) {
                    out.add(new Out(r[0], false));
                } else {
                    out.add(new Out(r[0] + " ".repeat(commentCol - r[0].length()) + r[1], false));
                }
            }
        }
    }
}
