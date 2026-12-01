package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.StatementKind;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.feature.CompletionContext.Type;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Decides what is being completed at a cursor, from the text of the cursor's line and the definition it is in. */
final class CompletionContextResolver {
    private static final Pattern IN_QUOTED_NAME = Pattern.compile("^\\s*\"([^\"]*)$");
    private static final Pattern IN_NONTERMINAL = Pattern.compile("<([^<>]*)$");
    private static final Pattern IN_BRACES = Pattern.compile("\\{([^{}]*)$");
    private static final Pattern WORD = Pattern.compile("[^\\s<>{}\\[\\]()|'\"=,]*$");
    private static final Pattern IN_VALUE = Pattern.compile("'([^']*)$");

    private CompletionContextResolver() { }

    static CompletionContext resolve(Analysis a, int cursor) {
        String text = a.text();
        int line = a.lines().position(cursor).line();
        int offset = Math.min(cursor, a.lines().lineEnd(line));   // a cursor inside a CRLF counts as before it
        int lineStart = a.lines().lineStart(line);
        String before = text.substring(lineStart, offset);
        String after = text.substring(offset, a.lines().lineEnd(line));
        EnclosingStatement st = EnclosingStatement.find(text, a.lines(), offset);

        Matcher m = IN_QUOTED_NAME.matcher(before);
        if (m.find()) {
            return context(Type.PARAMETER_NAME, a, offset, m.group(1).length(), st, after.startsWith("\""), false);
        }
        m = IN_NONTERMINAL.matcher(before);
        boolean ruleLike = st.kind() == StatementKind.RULE || st.kind() == StatementKind.UNKNOWN
                || st.kind() == StatementKind.PARAMETER && st.name().equals("start symbol");
        if (m.find() && (ruleLike || before.stripLeading().startsWith("<"))) {
            return context(Type.NONTERMINAL_NAME, a, offset, m.group(1).length(), st, after.startsWith(">"), false);
        }
        m = IN_BRACES.matcher(before);
        if (m.find()) {
            return braces(a, offset, before, m.group(1), st, after.startsWith("}"));
        }
        if (insideQuote(before) && st.kind() != StatementKind.PARAMETER) {
            return context(Type.NONE, a, offset, 0, st, false, false);
        }
        return outside(a, offset, before, st);
    }

    private static CompletionContext braces(Analysis a, int offset, String before, String inside,
                                            EnclosingStatement st, boolean closed) {
        if (st.kind() == StatementKind.ATTRIBUTE) {
            int comma = inside.lastIndexOf(',');
            String item = inside.substring(comma + 1);
            int eq = item.indexOf('=');
            if (eq < 0) {
                return context(Type.ATTRIBUTE_KEY, a, offset, item.stripLeading().length(), st, closed, false);
            }
            String value = item.substring(eq + 1);
            return context(Type.ATTRIBUTE_VALUE, a, offset, value.stripLeading().length(), st, closed, false);
        }
        boolean setContext = st.kind() == StatementKind.SET || st.kind() == StatementKind.TERMINAL;
        boolean leading = before.stripLeading().startsWith("{") && before.indexOf('}') < 0
                && st.kind() != StatementKind.SET && st.kind() != StatementKind.TERMINAL;
        if (!setContext || leading) {
            return context(Type.NONE, a, offset, 0, st, closed, false);
        }
        return context(Type.SET_NAME, a, offset, inside.stripLeading().length(), st, closed, false);
    }

    private static CompletionContext outside(Analysis a, int offset, String before, EnclosingStatement st) {
        boolean continuation = !before.isEmpty() && Character.isWhitespace(before.charAt(0))
                || before.startsWith("|") || st.sameLine();
        if (!continuation) {
            int typed = wordLength(before);
            return context(Type.STATEMENT_START, a, offset, typed, st, false, false);
        }
        return switch (st.kind()) {
            case PARAMETER -> {
                Matcher v = IN_VALUE.matcher(before);
                boolean quoted = v.find();
                yield context(Type.PARAMETER_VALUE, a, offset, quoted ? v.group(1).length() : wordLength(before), st,
                        false, quoted);
            }
            case RULE -> context(Type.RULE_BODY, a, offset, wordLength(before), st, false, false);
            case TERMINAL, SET -> context(Type.TERMINAL_BODY, a, offset, wordLength(before), st, false, false);
            default -> context(Type.NONE, a, offset, 0, st, false, false);
        };
    }

    private static int wordLength(String before) {
        Matcher m = WORD.matcher(before);
        return m.find() ? m.group().length() : 0;
    }

    /** Whether the cursor is inside an unfinished quoted literal ({@code '...}) on its line. */
    private static boolean insideQuote(String before) {
        int quotes = 0;
        for (int i = 0; i < before.length(); i++) {
            if (before.charAt(i) == '\'') {
                quotes++;
            }
        }
        return quotes % 2 == 1 && !before.stripLeading().startsWith("\"");
    }

    private static CompletionContext context(Type type, Analysis a, int offset, int typed, EnclosingStatement st,
                                             boolean closed, boolean quoted) {
        return new CompletionContext(type, a, new TextSpan(offset - typed, offset), st, closed, quoted);
    }
}
