package com.goldparser.grammar;

import com.goldparser.grammar.MetaToken.Kind;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the definitions (statements) of a GOLD grammar start and end in its token list. A definition starts with the
 * first token of a line that is followed by {@code =} ({@code "Name"}, {@code {Set}}, a terminal name), {@code @=}
 * (a terminal name) or {@code ::=} ({@code <Rule>}); it ends where the next one starts.
 */
public final class StatementBoundaries {

    /**
     * A definition as a range of token indexes.
     *
     * @param from index of its first token
     * @param to   index after its last token
     */
    public record Range(int from, int to) { }

    private StatementBoundaries() { }

    /**
     * @param toks the tokens of a grammar
     * @return the definitions in source order; tokens before the first definition start belong to the first one
     */
    public static List<Range> split(List<MetaToken> toks) {
        List<Range> out = new ArrayList<>();
        int pos = 0;
        while (pos < toks.size()) {
            int end = end(toks, pos);
            out.add(new Range(pos, end));
            pos = end;
        }
        return out;
    }

    /**
     * @param toks the tokens of a grammar
     * @param from index of the first token of a definition
     * @return the index after the definition's last token
     */
    public static int end(List<MetaToken> toks, int from) {
        int j = from + 1;
        while (j < toks.size() && !isStart(toks, j)) {
            j++;
        }
        return j;
    }

    /**
     * @param toks the tokens of a grammar
     * @param j    a token index
     * @return whether token {@code j} starts a definition
     */
    public static boolean isStart(List<MetaToken> toks, int j) {
        MetaToken t = toks.get(j);
        if (!t.firstOnLine()) {
            return false;
        }
        MetaToken next = j + 1 < toks.size() ? toks.get(j + 1) : null;
        return switch (t.kind()) {
            case QUOTED, SETREF -> next != null && next.isOp("=");
            case NONTERM -> next != null && next.isOp("::=");
            case IDENT -> {
                int k = j;
                while (k < toks.size() && toks.get(k).kind() == Kind.IDENT && toks.get(k).line() == t.line()) {
                    k++;
                }
                yield k < toks.size() && toks.get(k).line() == t.line()
                        && (toks.get(k).isOp("=") || toks.get(k).isOp("@="));
            }
            default -> false;
        };
    }
}
