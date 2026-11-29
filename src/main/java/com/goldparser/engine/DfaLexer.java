package com.goldparser.engine;

import com.goldparser.model.AdvanceMode;
import com.goldparser.model.CharSet;
import com.goldparser.model.CompiledGrammar;
import com.goldparser.model.DfaEdge;
import com.goldparser.model.DfaState;
import com.goldparser.model.EndingMode;
import com.goldparser.model.LexicalGroup;
import com.goldparser.model.Symbol;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Longest-match tokenizer driven by the grammar's DFA tables, including GOLD lexical groups (block and line
 * comments, nested or not).
 */
public final class DfaLexer implements LexicalAnalysis {

    private record Match(int symbol, int length) { }

    private final CompiledGrammar grammar;
    private final CharSequence input;
    private final TokenFactory tokens;
    private final int[][] lo;
    private final int[][] hi;
    private final int[][] target;
    private int offset;
    private int line = 1;
    private int column = 1;

    /**
     * @param grammar compiled tables
     * @param input   the text to tokenize
     * @param tokens  token factory
     */
    public DfaLexer(CompiledGrammar grammar, CharSequence input, TokenFactory tokens) {
        this.grammar = grammar;
        this.input = input;
        this.tokens = tokens;
        int n = grammar.dfaStates().size();
        lo = new int[n][];
        hi = new int[n][];
        target = new int[n][];
        for (int s = 0; s < n; s++) {
            List<int[]> entries = new ArrayList<>();
            for (DfaEdge e : grammar.dfaState(s).edges()) {
                for (CharSet.Range r : grammar.charSet(e.charSetIndex()).ranges()) {
                    entries.add(new int[] {r.lo(), r.hi(), e.target()});
                }
            }
            entries.sort(Comparator.comparingInt(a -> a[0]));
            lo[s] = new int[entries.size()];
            hi[s] = new int[entries.size()];
            target[s] = new int[entries.size()];
            for (int i = 0; i < entries.size(); i++) {
                lo[s][i] = entries.get(i)[0];
                hi[s][i] = entries.get(i)[1];
                target[s][i] = entries.get(i)[2];
            }
        }
    }

    private Position position() {
        return new Position(offset, line, column);
    }

    private void advance(int count) {
        for (int k = 0; k < count; k++) {
            char c = input.charAt(offset++);
            if (c == '\n' || (c == '\r' && (offset >= input.length() || input.charAt(offset) != '\n'))) {
                line++;
                column = 1;
            } else {
                column++;
            }
        }
    }

    private int step(int state, char c) {
        int[] l = lo[state];
        int a = 0;
        int b = l.length - 1;
        while (a <= b) {
            int mid = (a + b) >>> 1;
            if (c < l[mid]) {
                b = mid - 1;
            } else if (c > hi[state][mid]) {
                a = mid + 1;
            } else {
                return target[state][mid];
            }
        }
        return -1;
    }

    private Match match(int from) {
        int state = grammar.initialDfaState();
        int bestSymbol = -1;
        int bestLength = 0;
        int i = from;
        while (true) {
            DfaState ds = grammar.dfaState(state);
            if (ds.accepting() && i > from) {
                bestSymbol = ds.acceptSymbol();
                bestLength = i - from;
            }
            if (i >= input.length()) {
                break;
            }
            int next = step(state, input.charAt(i));
            if (next < 0) {
                break;
            }
            state = next;
            i++;
        }
        return bestSymbol < 0 ? null : new Match(bestSymbol, bestLength);
    }

    @Override
    public Token nextToken() {
        while (true) {
            Position start = position();
            if (offset >= input.length()) {
                return tokens.createToken(grammar.eofSymbol(), "", start, start);
            }
            Match m = match(offset);
            if (m == null) {
                String bad = String.valueOf(input.charAt(offset));
                advance(1);
                return tokens.createToken(grammar.errorSymbol(), bad, start, position());
            }
            Symbol sym = grammar.symbol(m.symbol());
            switch (sym.kind()) {
                case NOISE -> advance(m.length());
                case TERMINAL -> {
                    String text = input.subSequence(offset, offset + m.length()).toString();
                    advance(m.length());
                    return tokens.createToken(sym, text, start, position());
                }
                case GROUP_START -> {
                    Optional<LexicalGroup> group = grammar.groupByStart(m.symbol());
                    if (group.isPresent()) {
                        Token t = readGroup(group.get(), m, start);
                        if (t != null) {
                            return t;
                        }
                        break;
                    }
                    String text = input.subSequence(offset, offset + m.length()).toString();
                    advance(m.length());
                    return tokens.createToken(grammar.errorSymbol(), text, start, position());
                }
                default -> {
                    String text = input.subSequence(offset, offset + m.length()).toString();
                    advance(m.length());
                    return tokens.createToken(grammar.errorSymbol(), text, start, position());
                }
            }
        }
    }

    private static boolean isLineBreak(char c) {
        return c == '\n' || c == '\r';
    }

    /**
     * Consumes a whole group. Returns the container token, {@code null} if the container is noise, or an
     * Error token for a group left open at end of input.
     */
    private Token readGroup(LexicalGroup first, Match startMatch, Position startPos) {
        StringBuilder text = new StringBuilder();
        text.append(input, offset, offset + startMatch.length());
        advance(startMatch.length());
        Deque<LexicalGroup> stack = new ArrayDeque<>();
        stack.push(first);
        while (!stack.isEmpty()) {
            LexicalGroup cur = stack.peek();
            if (offset >= input.length()) {
                if (cur.ending() == EndingMode.OPEN) {
                    stack.pop();
                    continue;
                }
                return tokens.createToken(grammar.errorSymbol(), text.toString(), startPos, position());
            }
            if (cur.endSymbol() < 0 && isLineBreak(input.charAt(offset))) {
                stack.pop();
                continue;
            }
            Match m = match(offset);
            if (m != null) {
                if (m.symbol() == cur.endSymbol()) {
                    if (cur.ending() == EndingMode.CLOSED) {
                        text.append(input, offset, offset + m.length());
                        advance(m.length());
                    }
                    stack.pop();
                    continue;
                }
                Optional<LexicalGroup> nested = grammar.groupByStart(m.symbol());
                if (nested.isPresent() && cur.nesting().contains(grammar.groups().indexOf(nested.get()))) {
                    stack.push(nested.get());
                    text.append(input, offset, offset + m.length());
                    advance(m.length());
                    continue;
                }
                if (cur.advance() == AdvanceMode.TOKEN) {
                    text.append(input, offset, offset + m.length());
                    advance(m.length());
                    continue;
                }
            }
            text.append(input.charAt(offset));
            advance(1);
        }
        int container = first.containerSymbol();
        if (container < 0 || grammar.symbol(container).kind() == com.goldparser.model.SymbolKind.NOISE) {
            return null;
        }
        return tokens.createToken(grammar.symbol(container), text.toString(), startPos, position());
    }
}
