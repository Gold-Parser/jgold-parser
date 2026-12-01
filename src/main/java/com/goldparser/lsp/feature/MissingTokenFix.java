package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.diagnostic.Label;
import com.goldparser.lsp.analysis.Analysis;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "expected `=`, found ...": inserts the token the grammar parser says is missing. */
final class MissingTokenFix implements QuickFix {
    private static final Pattern HELP = Pattern.compile("^help: add `(.+)` here$");

    @Override
    public List<Fix> fixes(Analysis analysis, Diagnostic problem) {
        if (problem.expected().size() != 1 || !problem.hasLocation()) {
            return List.of();
        }
        String token = unquote(problem.expected().get(0));
        String text = analysis.text();
        for (Label l : problem.labels()) {
            Matcher m = HELP.matcher(l.text());
            if (l.primary() && m.matches()) {
                int at = Math.min(l.start().offset(), text.length());
                boolean spaceBefore = at > 0 && !Character.isWhitespace(text.charAt(at - 1));
                return List.of(fix(token, Edit.insert(at, (spaceBefore ? " " : "") + token)));
            }
        }
        int at = Math.min(problem.position().offset(), text.length());
        boolean spaceAfter = at < text.length() && !Character.isWhitespace(text.charAt(at));
        return List.of(fix(token, Edit.insert(at, token + (spaceAfter ? " " : ""))));
    }

    private static Fix fix(String token, Edit edit) {
        return new Fix("Insert `" + token + "`", List.of(edit), true);
    }

    private static String unquote(String name) {
        return name.length() >= 2 && name.startsWith("'") && name.endsWith("'")
                ? name.substring(1, name.length() - 1) : name;
    }
}
