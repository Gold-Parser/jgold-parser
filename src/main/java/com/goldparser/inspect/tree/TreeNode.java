package com.goldparser.inspect.tree;

import java.util.ArrayList;
import java.util.List;

/** A line of a tree and the lines below it. */
public final class TreeNode {
    private final String text;
    private final List<TreeNode> children = new ArrayList<>();

    /** @param text the text of the line */
    public TreeNode(String text) {
        this.text = text;
    }

    /**
     * @param childText the text of a new child
     * @return the new child
     */
    public TreeNode add(String childText) {
        return add(new TreeNode(childText));
    }

    /**
     * @param child an existing node
     * @return {@code child}, now the last child of this node
     */
    public TreeNode add(TreeNode child) {
        children.add(child);
        return child;
    }

    /** @return the text of the line */
    public String text() {
        return text;
    }

    /** @return the children, in order */
    public List<TreeNode> children() {
        return children;
    }

    /** @return whether the node has no children */
    public boolean isLeaf() {
        return children.isEmpty();
    }
}
