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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses GOLD program template text into a {@link PgtTemplate}, using the rules of GOLD Builder's own reader:
 * <ul>
 *   <li>a line is a tag line if it <em>starts</em> with {@code ##} in the first column; an indented {@code ##} is
 *       ordinary text. Everything after the tag name is its value;</li>
 *   <li>a value is trimmed, and a value wrapped in single quotes loses them and is trimmed again; there is no
 *       escape for a quote inside ({@code '''} is one quote character);</li>
 *   <li>a tag with a value is a one-line directive (a setting or a header field), a tag without one opens a block
 *       that a matching {@code ##END-...} line closes;</li>
 *   <li>blocks may only be placed where {@link BlockKind#mayAppearIn} allows, settings may not appear inside
 *       {@code ##PARAMETERS}, and header fields only at the top level.</li>
 * </ul>
 * Where GOLD would misread a malformed line (a setting without a value opens a block that swallows the rest of the
 * file; a mismatched {@code ##END-} closes whatever is open), this parser reports the line instead.
 */
final class PgtTemplateParser {
    private static final Pattern TAG_NAME = Pattern.compile("[A-Za-z][A-Za-z-]*");
    private static final Set<String> HEADER_TAGS = Set.of(
            "TEMPLATE-NAME", "LANGUAGE", "ENGINE-NAME", "SYSTEM-VERSION", "AUTHOR", "FILE-EXTENSION");

    /** A tag line: its upper-cased name, whether it carries a value, and the cleaned value. */
    private record TagLine(String name, boolean hasValue, String value) { }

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
        Map<String, String> header = new HashMap<>();
        StringBuilder notes = null;
        int notesLine = 0;

        for (int i = 0; i < count; i++) {
            int lineNo = i + 1;
            String line = lines[i];

            if (notes != null) {   // the body of a ##NOTES block is free text up to ##END-NOTES
                if (line.stripTrailing().equalsIgnoreCase("##END-NOTES")) {
                    header.put("NOTES", notes.toString());
                    notes = null;
                } else {
                    notes.append(notes.length() == 0 ? "" : "\n").append(line);
                }
                continue;
            }
            Optional<TagLine> tag = tagOf(line, lineNo);
            if (tag.isEmpty()) {
                stack.peek().children.add(new PgtTemplate.Text(line));
                continue;
            }

            TagLine t = tag.get();
            Frame current = stack.peek();
            if (t.name().equals("NOTES")) {
                if (t.hasValue()) {
                    header.put("NOTES", t.value());
                } else {
                    notes = new StringBuilder();
                    notesLine = lineNo;
                }
            } else if (HEADER_TAGS.contains(t.name())) {
                requireTopLevel(t, current, lineNo);
                requireValue(t, lineNo);
                header.put(t.name(), t.value());
            } else if (Setting.forTag(t.name()).isPresent()) {
                addSetting(Setting.forTag(t.name()).get(), t, current, lineNo);
            } else if (t.name().startsWith("END-")) {
                closeBlock(stack, t.name(), lineNo);
            } else if (BlockKind.forTag(t.name()).isPresent()) {
                if (t.hasValue()) {
                    throw error(lineNo, "##" + t.name() + " opens a block and takes no value");
                }
                openBlock(stack, BlockKind.forTag(t.name()).get(), t.name(), lineNo);
            } else {
                throw error(lineNo, "Unknown tag ##" + t.name());
            }
        }
        if (notes != null) {
            throw error(notesLine, "##NOTES is never closed with ##END-NOTES");
        }
        if (stack.size() > 1) {
            Frame open = stack.peek();
            throw error(open.line, "##" + open.tag + " is never closed with ##END-" + open.tag);
        }
        return new PgtTemplate(header(header), root.children, separator);
    }

    /**
     * @return the tag on this line, or empty for text. Only a line that begins with {@code ##} in column 0 is a tag.
     */
    private static Optional<TagLine> tagOf(String line, int lineNo) {
        if (!line.startsWith("##")) {
            return Optional.empty();
        }
        String body = line.substring(2).stripTrailing();   // the name starts right after "##": "## x" has no name
        int space = indexOfWhitespace(body);
        String name = space < 0 ? body : body.substring(0, space);
        if (!TAG_NAME.matcher(name).matches()) {
            throw error(lineNo, "Malformed tag line: a '##' in the first column must be followed by a tag name");
        }
        String rest = space < 0 ? "" : body.substring(space).strip();
        return Optional.of(new TagLine(name.toUpperCase(Locale.ROOT), !rest.isEmpty(), clean(rest)));
    }

    private static int indexOfWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    /** GOLD's value cleaning: if the (trimmed) value is wrapped in single quotes, drop them and trim again. */
    private static String clean(String value) {
        if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'")) {
            return value.substring(1, value.length() - 1).strip();
        }
        return value;
    }

    private void addSetting(Setting setting, TagLine tag, Frame current, int lineNo) {
        requireValue(tag, lineNo);
        if (current.kind == BlockKind.PARAMETERS) {
            throw error(lineNo, "##" + tag.name() + " is not allowed inside ##" + current.tag);
        }
        try {
            RenderSettings.defaults().with(setting, tag.value());   // validate now, to report the line
        } catch (IllegalArgumentException e) {
            throw error(lineNo, e.getMessage());
        }
        current.children.add(new PgtTemplate.SettingDirective(setting, tag.value()));
    }

    private static void requireValue(TagLine tag, int lineNo) {
        if (!tag.hasValue()) {
            throw error(lineNo, "##" + tag.name() + " needs a value (use '' for an empty one)");
        }
    }

    private static void requireTopLevel(TagLine tag, Frame current, int lineNo) {
        if (current.kind != null) {
            throw error(lineNo, "##" + tag.name() + " is only allowed at the top level, not inside ##" + current.tag);
        }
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

    private static TemplateException error(int line, String message) {
        return new TemplateException("template line " + line + ": " + message);
    }
}
