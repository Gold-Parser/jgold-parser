package com.goldparser.visitor;

import com.goldparser.engine.ParseNode;
import com.goldparser.engine.Reduction;
import com.goldparser.engine.Token;

/** Visitor that renders the reduction tree as indented text. */
public final class TreePrinter implements ParseTreeVisitor<Void> {
    private final StringBuilder out = new StringBuilder();
    private int depth;

    /**
     * @param root a tree
     * @return its indented text rendering
     */
    public static String print(ParseNode root) {
        TreePrinter p = new TreePrinter();
        root.accept(p);
        return p.out.toString();
    }

    @Override
    public Void visitToken(Token token) {
        out.append("  ".repeat(depth)).append(token.symbol().displayName())
                .append(" = \"").append(token.text()).append("\"\n");
        return null;
    }

    @Override
    public Void visitReduction(Reduction r) {
        out.append("  ".repeat(depth)).append(r.describe()).append('\n');
        depth++;
        r.children().forEach(c -> c.accept(this));
        depth--;
        return null;
    }
}
