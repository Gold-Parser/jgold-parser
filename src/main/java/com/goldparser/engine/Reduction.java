package com.goldparser.engine;

import com.goldparser.model.Production;
import com.goldparser.model.Symbol;
import com.goldparser.visitor.ParseTreeVisitor;
import java.util.List;

/**
 * The result of applying a production: GOLD's "reduction". Each node keeps a reference to its
 * {@link Production} and its child nodes; no semantic code lives in the grammar.
 *
 * @param production the production that was applied
 * @param head       the head nonterminal
 * @param children   one node per handle symbol, in order
 * @param position   start position of the first child (or of the lookahead for empty productions)
 *                   ({@link #end()} is the end of the last child, or {@code position} when there are none)
 */
public record Reduction(Production production, Symbol head, List<ParseNode> children, Position position)
        implements ParseNode {

    public Reduction {
        children = List.copyOf(children);
    }

    @Override
    public Symbol symbol() {
        return head;
    }

    @Override
    public Position end() {
        return children.isEmpty() ? position : children.get(children.size() - 1).end();
    }

    /** @return child {@code i} */
    public ParseNode child(int i) {
        return children.get(i);
    }

    /** @return number of children */
    public int size() {
        return children.size();
    }

    /** @return BNF text of the applied production, e.g. {@code <Value> ::= '(' <Add Exp> ')'} */
    public String describe() {
        StringBuilder sb = new StringBuilder(head.displayName()).append(" ::=");
        if (children.isEmpty()) {
            sb.append(" <>");
        }
        children.forEach(c -> sb.append(' ').append(c.symbol().displayName()));
        return sb.toString();
    }

    @Override
    public <R> R accept(ParseTreeVisitor<R> visitor) {
        return visitor.visitReduction(this);
    }
}
