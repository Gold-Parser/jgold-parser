package com.goldparser.template.pgt;

import java.util.List;

/**
 * A parsed program template: header, body tree and the line separator the template file uses (kept so that
 * generated files match the template's own line endings).
 *
 * @param header        descriptive fields
 * @param body          top-level nodes
 * @param lineSeparator {@code "\r\n"} or {@code "\n"}
 */
record PgtTemplate(TemplateHeader header, List<Node> body, String lineSeparator) {

    /** @return the settings the template makes in its head, before its first line of text or block */
    RenderSettings headSettings() {
        RenderSettings settings = RenderSettings.defaults();
        for (Node node : body) {
            if (node instanceof SettingDirective s) {
                settings = settings.with(s.setting(), s.value());
            } else {
                break;
            }
        }
        return settings;
    }

    /** An element of the template body. */
    sealed interface Node permits Text, SettingDirective, Block { }

    /**
     * One line of literal text, possibly containing {@code %Variable%} references.
     *
     * @param content the line without its line terminator
     */
    record Text(String content) implements Node { }

    /**
     * A {@code ##TAG value} option directive.
     *
     * @param setting the option
     * @param value   its value
     */
    record SettingDirective(Setting setting, String value) implements Node { }

    /**
     * A block with its contents.
     *
     * @param kind     the block type
     * @param children nodes between the opening and closing tags
     */
    record Block(BlockKind kind, List<Node> children) implements Node {
        Block {
            children = List.copyOf(children);
        }
    }

    PgtTemplate {
        body = List.copyOf(body);
    }
}
