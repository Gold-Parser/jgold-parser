package com.goldparser.engine.state;

import com.goldparser.engine.ParseNode;
import com.goldparser.engine.Position;
import com.goldparser.engine.Reduction;
import com.goldparser.model.LalrAction;
import com.goldparser.model.Production;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pops the handle, builds a {@link Reduction} and hands it to {@link GotoPhase}.
 *
 * @param action the reduce entry being executed
 */
public record ReducePhase(LalrAction.Reduce action) implements ParserPhase {
    @Override
    public ParserPhase execute(ParseContext ctx) {
        Production p = ctx.grammar().production(action.target());
        List<ParseNode> children = new ArrayList<>(p.size());
        for (int i = 0; i < p.size(); i++) {
            children.add(ctx.pop().node());
        }
        Collections.reverse(children);
        Position pos = children.isEmpty() ? ctx.lookahead().position() : children.get(0).position();
        Reduction r = ctx.factory().createReduction(p, ctx.grammar().symbol(p.head()), children, pos);
        ctx.listener().reduced(r);
        ctx.semantic().onReduction(r);
        return new GotoPhase(r);
    }
}
