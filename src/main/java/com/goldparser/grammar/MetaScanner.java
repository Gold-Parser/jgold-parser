package com.goldparser.grammar;

import com.goldparser.engine.Position;
import com.goldparser.grammar.MetaToken.Kind;
import java.util.ArrayList;
import java.util.List;

/** Hand-written scanner for the GOLD meta-language. */
public final class MetaScanner {
    private static final String STOPPERS = "'\"{}[]()|=*+?!<>-";

    private final CharSequence s;
    private final int n;
    private int i;
    private int line = 1;
    private int lineStart;
    private int tokStart;
    private Position tokPos = new Position(0, 1, 1);
    private boolean first = true;
    private final List<MetaToken> out = new ArrayList<>();
    private final List<GrammarSyntaxException.Problem> problems = new ArrayList<>();
    private final List<Comment> comments = new ArrayList<>();

    /**
     * A comment ({@code ! ...} or {@code !* ... *!}); comments are not tokens.
     *
     * @param start where the comment starts (inclusive)
     * @param end   where it ends (exclusive); for a line comment the end of the line, without the line break
     */
    public record Comment(Position start, Position end) { }

    /**
     * Scanner output.
     *
     * @param tokens   the tokens found; a problem token is simply missing
     * @param problems the lexical problems found (the scanner skips to the next line after each)
     * @param comments the comments found, in source order (an unterminated block comment is not included)
     */
    public record Result(List<MetaToken> tokens, List<GrammarSyntaxException.Problem> problems,
                         List<Comment> comments) { }

    private MetaScanner(CharSequence source) {
        this.s = source;
        this.n = source.length();
    }

    public static Result scan(CharSequence source) {
        MetaScanner sc = new MetaScanner(source);
        sc.run();
        return new Result(sc.out, sc.problems, sc.comments);
    }

    /** Whitespace as GOLD sees it: also the no-break spaces that legacy editors leave in grammar files. */
    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || c == '\u00A0' || c == '\u2007' || c == '\u202F' || c == '\uFEFF';
    }

    private Position positionAt(int offset) {
        return new Position(offset, line, offset - lineStart + 1);
    }

    /** Emits a token spanning from the start of the current token to the current offset. */
    private void emit(Kind kind, String text) {
        out.add(new MetaToken(kind, text, tokPos, positionAt(i), first));
        first = false;
    }

    private boolean at(String str) {
        for (int k = 0; k < str.length(); k++) {
            if (i + k >= n || s.charAt(i + k) != str.charAt(k)) {
                return false;
            }
        }
        return true;
    }

    /** A problem spanning the current token so far (at least one character). */
    private GrammarSyntaxException error(String msg) {
        int stop = Math.min(Math.max(i, tokStart + 1), n);
        int lineEnd = tokStart;
        while (lineEnd < n && s.charAt(lineEnd) != '\n') {
            lineEnd++;
        }
        return new GrammarSyntaxException(msg, tokPos, positionAt(Math.min(stop, Math.max(lineEnd, tokStart + 1))));
    }

    private boolean isIdentChar(char c) {
        return !isSpace(c) && STOPPERS.indexOf(c) < 0;
    }

    private void run() {
        while (i < n) {
            tokStart = i;
            tokPos = positionAt(i);
            try {
                step();
            } catch (GrammarSyntaxException e) {
                problems.addAll(e.problems());
                while (i < n && s.charAt(i) != '\n') {
                    i++;
                }
            }
        }
    }

    private void step() {
        char c = s.charAt(i);
        if (c == '\n') {
            line++;
            i++;
            lineStart = i;
            first = true;
        } else if (isSpace(c)) {
            i++;
        } else if (c == '!') {
            comment();
        } else if (c == '\'') {
            string();
        } else if (c == '"') {
            int j = i + 1;
            while (j < n && s.charAt(j) != '"' && s.charAt(j) != '\n') {
                j++;
            }
            if (j >= n || s.charAt(j) != '"') {
                throw error("Unterminated quoted name");
            }
            String name = s.subSequence(i + 1, j).toString();
            i = j + 1;
            emit(Kind.QUOTED, name);
        } else if (c == '[') {
            setLiteral();
        } else if (c == '{') {
            setRef();
        } else if (c == '<' && nonTerminal()) {
            return;
        } else if (c == '<' || c == '>') {
            i++;
            emit(Kind.IDENT, String.valueOf(c));
        } else if (at("::=")) {
            i += 3;
            emit(Kind.OP, "::=");
        } else if (at("@=")) {
            i += 2;
            emit(Kind.OP, "@=");
        } else if ("=|()*+?-".indexOf(c) >= 0) {
            i++;
            emit(Kind.OP, String.valueOf(c));
        } else if (isIdentChar(c) && !(c == ':' && at("::="))) {
            ident();
        } else {
            throw error("Unexpected character '" + c + "'");
        }
    }

    private void comment() {
        if (i + 1 < n && s.charAt(i + 1) == '*') {
            int depth = 1;
            i += 2;
            while (i < n && depth > 0) {
                if (at("!*")) {
                    depth++;
                    i += 2;
                } else if (at("*!")) {
                    depth--;
                    i += 2;
                } else {
                    if (s.charAt(i) == '\n') {
                        line++;
                        first = true;
                        lineStart = i + 1;
                    }
                    i++;
                }
            }
            if (depth > 0) {
                // report on the opening "!*" only: the comment's end is the end of the file
                throw new GrammarSyntaxException("Unterminated block comment", tokPos,
                        new Position(tokStart + 2, tokPos.line(), tokPos.column() + 2));
            }
        } else {
            while (i < n && s.charAt(i) != '\n') {
                i++;
            }
        }
        comments.add(new Comment(tokPos, positionAt(i)));
    }

    /** Quoted literal; a lone {@code ''} denotes one quote character. */
    private void string() {
        i++;
        StringBuilder sb = new StringBuilder();
        if (i < n && s.charAt(i) == '\'' && (i + 1 >= n || s.charAt(i + 1) != '\'')) {
            i++;
            emit(Kind.STRING, "'");
            return;
        }
        while (true) {
            if (i >= n || s.charAt(i) == '\n') {
                throw error("Unterminated literal");
            }
            char ch = s.charAt(i);
            if (ch == '\'') {
                if (i + 1 < n && s.charAt(i + 1) == '\'') {
                    sb.append('\'');
                    i += 2;
                    continue;
                }
                i++;
                break;
            }
            sb.append(ch);
            i++;
        }
        emit(Kind.STRING, sb.toString());
    }

    /** Literal set: {@code [abc]}, with single quotes protecting special characters. */
    private void setLiteral() {
        i++;
        StringBuilder sb = new StringBuilder();
        boolean inRun = false;
        while (true) {
            if (i >= n) {
                throw error("Unterminated set literal");
            }
            char ch = s.charAt(i);
            if (inRun) {
                if (ch == '\'') {
                    inRun = false;
                } else {
                    sb.append(ch);
                }
                i++;
                continue;
            }
            if (ch == ']') {
                i++;
                break;
            }
            if (ch == '\n') {
                throw error("Unterminated set literal");
            }
            if (ch == '\'') {
                if (i + 1 < n && s.charAt(i + 1) == '\'') {
                    sb.append('\'');
                    i += 2;
                } else {
                    inRun = true;
                    i++;
                }
                continue;
            }
            sb.append(ch);
            i++;
        }
        emit(Kind.SETLIT, sb.toString());
    }

    private void setRef() {
        int depth = 0;
        int j = i;
        while (j < n) {
            char ch = s.charAt(j);
            if (ch == '{') {
                depth++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0) {
                    break;
                }
            } else if (ch == '\n') {
                throw error("Unterminated {set}");
            }
            j++;
        }
        if (j >= n) {
            throw error("Unterminated {set}");
        }
        String inner = s.subSequence(i + 1, j).toString().trim();
        i = j + 1;
        emit(Kind.SETREF, inner);
    }

    /** @return {@code true} if a {@code <Name>} token was consumed */
    private boolean nonTerminal() {
        int j = i + 1;
        while (j < n && s.charAt(j) != '>' && s.charAt(j) != '\n') {
            j++;
        }
        if (j < n && s.charAt(j) == '>') {
            String inner = s.subSequence(i + 1, j).toString().trim();
            i = j + 1;
            emit(Kind.NONTERM, inner);
            return true;
        }
        return false;
    }

    private void ident() {
        int start = i;
        while (i < n) {
            char ch = s.charAt(i);
            if (ch == '@' && i + 1 < n && s.charAt(i + 1) == '=') {
                break;
            }
            if (ch == ':' && at("::=")) {
                break;
            }
            if (isIdentChar(ch) || (ch == '-' && i > start && i + 1 < n && isIdentChar(s.charAt(i + 1)))) {
                i++;
            } else {
                break;
            }
        }
        if (i == start) {
            throw error("Unexpected character '" + s.charAt(i) + "'");
        }
        emit(Kind.IDENT, s.subSequence(start, i).toString());
    }
}
