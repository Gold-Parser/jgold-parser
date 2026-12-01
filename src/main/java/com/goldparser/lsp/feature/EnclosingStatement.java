package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.LineIndex;
import com.goldparser.lsp.analysis.StatementKind;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which definition the cursor is in, found from the text of the lines up to the cursor: that holds while the user is
 * typing, when the definition is incomplete and the scanner cannot tokenize it.
 *
 * @param kind what the definition is, {@link StatementKind#UNKNOWN} if none starts above the cursor
 * @param name the parameter's name (lower case) or the terminal an attribute list is for; empty otherwise
 * @param sameLine whether the definition starts on the cursor's line
 */
record EnclosingStatement(StatementKind kind, String name, boolean sameLine) {
    private static final Pattern PARAMETER = Pattern.compile("^\\s*\"([^\"]*)\"\\s*=");
    private static final Pattern SET = Pattern.compile("^\\s*\\{[^}]*\\}\\s*=");
    private static final Pattern RULE = Pattern.compile("^\\s*<[^>]*>\\s*::=");
    private static final Pattern TERMINAL = Pattern.compile(
            "^\\s*([^\\s=@|\"<{(\\['!]+(?:[ \\t]+[^\\s=@|\"<{(\\['!]+)*)\\s*(@=|=)");

    static EnclosingStatement find(String text, LineIndex lines, int offset) {
        int line = lines.position(offset).line();
        for (int l = line; l >= 0; l--) {
            int end = l == line ? offset : lines.lineEnd(l);
            String content = text.substring(lines.lineStart(l), end);
            boolean same = l == line;
            Matcher m = PARAMETER.matcher(content);
            if (m.find()) {
                return new EnclosingStatement(StatementKind.PARAMETER, m.group(1).strip().toLowerCase(), same);
            }
            if (SET.matcher(content).find()) {
                return new EnclosingStatement(StatementKind.SET, "", same);
            }
            if (RULE.matcher(content).find()) {
                return new EnclosingStatement(StatementKind.RULE, "", same);
            }
            m = TERMINAL.matcher(content);
            if (m.find()) {
                boolean attribute = m.group(2).equals("@=");
                return new EnclosingStatement(attribute ? StatementKind.ATTRIBUTE : StatementKind.TERMINAL,
                        m.group(1).strip(), same);
            }
        }
        return new EnclosingStatement(StatementKind.UNKNOWN, "", false);
    }
}
