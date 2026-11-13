package com.goldparser.demo;

import com.goldparser.engine.ParseNode;
import com.goldparser.engine.Reduction;
import com.goldparser.engine.Token;
import com.goldparser.visitor.ParseTreeVisitor;

/**
 * Evaluates an arithmetic reduction tree. It works on the shape of each reduction (1, 2 or 3 children), so
 * the same visitor serves both the stratified grammar and the ambiguous, precedence-resolved one.
 */
public final class ExpressionEvaluator implements ParseTreeVisitor<Double> {

    @Override
    public Double visitToken(Token token) {
        return Double.parseDouble(token.text());
    }

    @Override
    public Double visitReduction(Reduction r) {
        return switch (r.size()) {
            case 1 -> r.child(0).accept(this);                       // chain rule or Number
            case 2 -> -r.child(1).accept(this);                      // '-' <Value>
            case 3 -> {
                ParseNode first = r.child(0);
                if (first instanceof Token t && t.text().equals("(")) {
                    yield r.child(1).accept(this);                   // '(' expr ')'
                }
                double left = first.accept(this);
                double right = r.child(2).accept(this);
                String op = ((Token) r.child(1)).text();
                yield switch (op) {
                    case "+" -> left + right;
                    case "-" -> left - right;
                    case "*" -> left * right;
                    case "/" -> {
                        if (right == 0) {
                            throw new ArithmeticException("division by zero");
                        }
                        yield left / right;
                    }
                    default -> throw new IllegalStateException("Unknown operator " + op);
                };
            }
            default -> throw new IllegalStateException("Unexpected reduction: " + r.describe());
        };
    }
}
