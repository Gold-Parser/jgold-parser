package com.goldparser.grammar;

import com.goldparser.grammar.MetaToken.Kind;
import java.util.ArrayList;
import java.util.List;

/** Hand-written scanner for the GOLD meta-language. */
final class MetaScanner {
    private static final String STOPPERS = "'\"{}[]()|=*+?!<>-";

    private final CharSequence s;
    private final int n;
    private int i;
    private int line = 1;
    private boolean first = true;
    private final List<MetaToken> out = new ArrayList<>();

    private MetaScanner(CharSequence source) {
        this.s = source;
        this.n = source.length();
    }

    static List<MetaToken> scan(CharSequence source) {
        MetaScanner sc = new MetaScanner(source);
        sc.run();
        return sc.out;
    }

    private void emit(Kind kind, String text) {
        out.add(new MetaToken(kind, text, line, first));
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

    private GrammarSyntaxException error(String msg) {
        return new GrammarSyntaxException(msg, line);
    }

    private boolean isIdentChar(char c) {
        return !Character.isWhitespace(c) && STOPPERS.indexOf(c) < 0;
    }

    private void run() {
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\n') {
                line++;
                first = true;
                i++;
            } else if (Character.isWhitespace(c)) {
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
                emit(Kind.QUOTED, s.subSequence(i + 1, j).toString());
                i = j + 1;
            } else if (c == '[') {
                setLiteral();
            } else if (c == '{') {
                setRef();
            } else if (c == '<' && nonTerminal()) {
                continue;
            } else if (c == '<' || c == '>') {
                emit(Kind.IDENT, String.valueOf(c));
                i++;
            } else if (at("::=")) {
                emit(Kind.OP, "::=");
                i += 3;
            } else if (at("@=")) {
                emit(Kind.OP, "@=");
                i += 2;
            } else if ("=|()*+?-".indexOf(c) >= 0) {
                emit(Kind.OP, String.valueOf(c));
                i++;
            } else if (isIdentChar(c) && !(c == ':' && at("::="))) {
                ident();
            } else {
                throw error("Unexpected character '" + c + "'");
            }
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
                    }
                    i++;
                }
            }
            if (depth > 0) {
                throw error("Unterminated block comment");
            }
        } else {
            while (i < n && s.charAt(i) != '\n') {
                i++;
            }
        }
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
        emit(Kind.SETREF, s.subSequence(i + 1, j).toString().trim());
        i = j + 1;
    }

    /** @return {@code true} if a {@code <Name>} token was consumed */
    private boolean nonTerminal() {
        int j = i + 1;
        while (j < n && s.charAt(j) != '>' && s.charAt(j) != '\n') {
            j++;
        }
        if (j < n && s.charAt(j) == '>') {
            emit(Kind.NONTERM, s.subSequence(i + 1, j).toString().trim());
            i = j + 1;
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
