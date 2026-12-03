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
import java.util.function.Consumer;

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
    private Consumer<Lexeme> lexemeListener;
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

    /**
     * Reports what the lexer consumes without returning it as a token: noise, and the parts of lexical groups
     * such as comments. Groups left open at the end of input are not reported, as they come back as one Error token.
     *
     * @param listener receives each lexeme, before the token that follows it is returned
     * @return this lexer
     */
    public DfaLexer onLexeme(Consumer<Lexeme> listener) {
        this.lexemeListener = listener;
        return this;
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
                case NOISE -> {
                    advance(m.length());
                    if (lexemeListener != null) {
                        lexemeListener.accept(lexeme(sym, null, offset - m.length(), start));
                    }
                }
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

    private Lexeme lexeme(Symbol symbol, LexicalGroup group, int from, Position start) {
        return new Lexeme(symbol, input.subSequence(from, offset).toString(), start, position(),
                Optional.ofNullable(group));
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
        GroupTrace trace = new GroupTrace();
        take(startMatch, first, text, trace);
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
                        take(m, cur, text, trace);
                    }
                    stack.pop();
                    continue;
                }
                Optional<LexicalGroup> nested = grammar.groupByStart(m.symbol());
                if (nested.isPresent() && cur.nesting().contains(grammar.groups().indexOf(nested.get()))) {
                    stack.push(nested.get());
                    take(m, nested.get(), text, trace);
                    continue;
                }
                if (cur.advance() == AdvanceMode.TOKEN) {
                    take(m, cur, text, trace);
                    continue;
                }
            }
            trace.beginText(cur);
            text.append(input.charAt(offset));
            advance(1);
        }
        trace.report();
        int container = first.containerSymbol();
        if (container < 0 || grammar.symbol(container).kind() == com.goldparser.model.SymbolKind.NOISE) {
            return null;
        }
        return tokens.createToken(grammar.symbol(container), text.toString(), startPos, position());
    }

    /** Consumes a matched symbol as part of a group. */
    private void take(Match m, LexicalGroup group, StringBuilder text, GroupTrace trace) {
        trace.endText();
        Position start = position();
        int from = offset;
        text.append(input, offset, offset + m.length());
        advance(m.length());
        if (lexemeListener != null) {
            trace.add(lexeme(grammar.symbol(m.symbol()), group, from, start));
        }
    }

    /**
     * Remembers the lexemes of a group while it is read, so that they are reported only if the group closes
     * properly. Characters that match no symbol of their own are gathered into one lexeme per run, labelled with
     * the group's container symbol.
     */
    private final class GroupTrace {
        private final List<Lexeme> lexemes = new ArrayList<>();
        private LexicalGroup textGroup;
        private int textFrom;
        private Position textStart;

        void add(Lexeme lexeme) {
            lexemes.add(lexeme);
        }

        /** Notes that the next character is plain group text. */
        void beginText(LexicalGroup group) {
            if (lexemeListener == null) {
                return;
            }
            if (textGroup != group) {
                endText();
            }
            if (textGroup == null) {
                textGroup = group;
                textFrom = offset;
                textStart = position();
            }
        }

        /** Closes the run of plain text, if one is open. */
        void endText() {
            if (textGroup == null) {
                return;
            }
            int container = textGroup.containerSymbol() >= 0 ? textGroup.containerSymbol() : textGroup.startSymbol();
            add(lexeme(grammar.symbol(container), textGroup, textFrom, textStart));
            textGroup = null;
        }

        /** Hands everything collected to the listener. */
        void report() {
            endText();
            if (lexemeListener != null) {
                lexemes.forEach(lexemeListener);
            }
        }
    }
}
