package com.goldparser.inspect.tree;

/** Draws a {@link TreeNode} as text. */
public final class TreeRenderer {
    private final TreeStyle style;

    /** @param style the characters to draw with */
    public TreeRenderer(TreeStyle style) {
        this.style = style;
    }

    /**
     * @param root the top of the tree
     * @return one line per node, each ending in a line feed
     */
    public String render(TreeNode root) {
        StringBuilder out = new StringBuilder(root.text()).append('\n');
        renderChildren(root, "", out);
        return out.toString();
    }

    private void renderChildren(TreeNode node, String prefix, StringBuilder out) {
        int last = node.children().size() - 1;
        for (int i = 0; i <= last; i++) {
            TreeNode child = node.children().get(i);
            out.append(prefix).append(style.branch(i == last)).append(child.text()).append('\n');
            renderChildren(child, prefix + style.continuation(i == last), out);
        }
    }
}
