package com.goldparser.model;

import java.util.List;

/**
 * One grammar production {@code head ::= body}.
 *
 * @param index position in the production table
 * @param head  symbol index of the head nonterminal
 * @param body  symbol indices of the handle (empty for a nullable production)
 */
public record Production(int index, int head, List<Integer> body) {
    public Production {
        body = List.copyOf(body);
    }

    /** @return number of symbols in the handle */
    public int size() {
        return body.size();
    }

    /** @return {@code true} if the handle is empty */
    public boolean isEmpty() {
        return body.isEmpty();
    }
}
