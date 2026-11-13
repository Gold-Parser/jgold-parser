package com.goldparser.template.pgt;

import com.goldparser.template.TemplateException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses GOLD program template text into a {@link PgtTemplate}. A line whose first non-blank characters are
 * {@code ##} followed by an upper-case word is a tag line and never reaches the output; every other line is
 * literal text. Malformed structure (unknown tags, unbalanced or misplaced blocks) is reported with line numbers.
 */
final class PgtTemplateParser {
    private static final Pattern TAG_LINE = Pattern.compile("##([A-Za-z][A-Za-z-]*)(?:\\s+(.*))?");
    private static final Set<String> METADATA_TAGS = Set.of(
            "TEMPLATE-NAME", "LANGUAGE", "ENGINE-NAME", "SYSTEM-VERSION", "AUTHOR", "FILE-EXTENSION");

    /** An open block while parsing. */
    private static final class Frame {
        final BlockKind kind;
        final String tag;
        final int line;
        final List<PgtTemplate.Node> children = new ArrayList<>();

        Frame(BlockKind kind, String tag, int line) {
            this.kind = kind;
            this.tag = tag;
            this.line = line;
        }
    }

    /**
     * @param text the template file content
     * @return the parsed template
     * @throws TemplateException on malformed structure
     */
    PgtTemplate parse(String text) {
        String separator = text.contains("\r\n") ? "\r\n" : "\n";
        String[] lines = text.split("\r?\n", -1);
        int count = lines.length;
        if (count > 0 && lines[count - 1].isEmpty()) {
            count--; // the file ended with a line terminator
        }

        Deque<Frame> stack = new ArrayDeque<>();
        Frame root = new Frame(null, null, 0);
        stack.push(root);
        Map<String, String> metadata = new HashMap<>();
        StringBuilder notes = null;
        int notesLine = 0;

        for (int i = 0; i < count; i++) {
            int lineNo = i + 1;
            String line = lines[i];
            Optional<String[]> tag = tagOf(line);

            if (notes != null) {
                if (tag.isPresent() && tag.get()[0].equals("END-NOTES")) {
                    metadata.put("NOTES", notes.toString());
                    notes = null;
                } else {
                    notes.append(notes.length() == 0 ? "" : "\n").append(line);
                }
                continue;
            }
            if (tag.isEmpty()) {
                stack.peek().children.add(new PgtTemplate.Text(line));
                continue;
            }

            String name = tag.get()[0];
            String value = unquote(tag.get()[1]);
            if (name.equals("NOTES")) {
                notes = new StringBuilder();
                notesLine = lineNo;
            } else if (METADATA_TAGS.contains(name)) {
                metadata.put(name, value);
            } else if (Setting.forTag(name).isPresent()) {
                Setting setting = Setting.forTag(name).get();
                try {
                    RenderSettings.defaults().with(setting, value); // validate now, to report the line
                } catch (IllegalArgumentException e) {
                    throw error(lineNo, e.getMessage());
                }
                stack.peek().children.add(new PgtTemplate.SettingDirective(setting, value));
            } else if (name.startsWith("END-")) {
                closeBlock(stack, name, lineNo);
            } else if (BlockKind.forTag(name).isPresent()) {
                openBlock(stack, BlockKind.forTag(name).get(), name, lineNo);
            } else {
                throw error(lineNo, "Unknown tag ##" + name);
            }
        }
        if (notes != null) {
            throw error(notesLine, "##NOTES is never closed with ##END-NOTES");
        }
        if (stack.size() > 1) {
            Frame open = stack.peek();
            throw error(open.line, "##" + open.tag + " is never closed with ##END-" + open.tag);
        }

        return new PgtTemplate(header(metadata), root.children, separator);
    }

    private static Optional<String[]> tagOf(String line) {
        String trimmed = line.strip();
        if (!trimmed.startsWith("##")) {
            return Optional.empty();
        }
        java.util.regex.Matcher m = TAG_LINE.matcher(trimmed);
        if (!m.matches()) {
            return Optional.empty();
        }
        String rest = m.group(2) == null ? "" : m.group(2).strip();
        return Optional.of(new String[] {m.group(1).toUpperCase(Locale.ROOT), rest});
    }

    private void openBlock(Deque<Frame> stack, BlockKind kind, String tag, int line) {
        Frame parent = stack.peek();
        if (!kind.mayAppearIn(parent.kind)) {
            throw error(line, "##" + tag + " is not allowed "
                    + (parent.kind == null ? "at the top level" : "inside ##" + parent.tag));
        }
        stack.push(new Frame(kind, tag, line));
    }

    private void closeBlock(Deque<Frame> stack, String endTag, int line) {
        Frame top = stack.peek();
        if (top.kind == null) {
            throw error(line, "##" + endTag + " has no matching opening tag");
        }
        if (!endTag.equals("END-" + top.tag)) {
            throw error(line, "##" + endTag + " does not match ##" + top.tag + " opened at line " + top.line);
        }
        stack.pop();
        stack.peek().children.add(new PgtTemplate.Block(top.kind, top.children));
    }

    private static TemplateHeader header(Map<String, String> m) {
        String ext = m.getOrDefault("FILE-EXTENSION", "txt").strip();
        if (ext.startsWith(".")) {
            ext = ext.substring(1);
        }
        return new TemplateHeader(m.getOrDefault("TEMPLATE-NAME", ""), m.getOrDefault("LANGUAGE", ""),
                m.getOrDefault("ENGINE-NAME", ""), m.getOrDefault("SYSTEM-VERSION", ""),
                m.getOrDefault("AUTHOR", ""), ext.isEmpty() ? "txt" : ext, m.getOrDefault("NOTES", ""));
    }

    /** Removes surrounding single quotes; {@code ''} inside quotes stands for one quote. */
    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'")) {
            return value.substring(1, value.length() - 1).replace("''", "'");
        }
        return value;
    }

    private static TemplateException error(int line, String message) {
        return new TemplateException("template line " + line + ": " + message);
    }
}
