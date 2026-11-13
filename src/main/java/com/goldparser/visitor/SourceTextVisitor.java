package com.goldparser.visitor;

import com.goldparser.engine.Reduction;
import com.goldparser.engine.Token;
import java.util.stream.Collectors;

/** Visitor that returns the token texts under a node, joined by single spaces. */
public final class SourceTextVisitor implements ParseTreeVisitor<String> {
    @Override
    public String visitToken(Token token) {
        return token.text();
    }

    @Override
    public String visitReduction(Reduction r) {
        return r.children().stream().map(c -> c.accept(this)).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" "));
    }
}
