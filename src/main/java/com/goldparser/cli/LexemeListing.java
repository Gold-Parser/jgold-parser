package com.goldparser.cli;

import com.goldparser.engine.Lexeme;
import com.goldparser.model.Symbol;
import java.util.List;

/** Draws lexemes one per line: {@code line:col-line:col  [start,end)  Symbol  "text"}, columns aligned. */
final class LexemeListing {
    private LexemeListing() { }

    /** @return one line per lexeme, each ending with {@code \n}; empty if there are none */
    static String render(List<Lexeme> lexemes) {
        List<String[]> rows = lexemes.stream().map(LexemeListing::row).toList();
        int spanWidth = widest(rows, 0);
        int rangeWidth = widest(rows, 1);
        int symbolWidth = widest(rows, 2);
        StringBuilder sb = new StringBuilder();
        for (String[] row : rows) {
            sb.append(pad(row[0], spanWidth)).append("  ")
                    .append(pad(row[1], rangeWidth)).append("  ")
                    .append(pad(row[2], symbolWidth)).append("  ")
                    .append(row[3]).append('\n');
        }
        return sb.toString();
    }

    private static String[] row(Lexeme lexeme) {
        return new String[] {
            lexeme.start().line() + ":" + lexeme.start().column() + "-" + lexeme.end().line() + ":"
                    + lexeme.end().column(),
            "[" + lexeme.start().offset() + "," + lexeme.end().offset() + ")",
            symbolLabel(lexeme),
            "\"" + TextEscapes.escape(lexeme.text()) + "\""};
    }

    /** The symbol, with its kind unless it is a plain terminal, and where it lies if inside a group. */
    private static String symbolLabel(Lexeme lexeme) {
        Symbol symbol = lexeme.symbol();
        String kind = switch (symbol.kind()) {
            case NOISE -> "Whitespace";
            case END_OF_FILE -> "End Of File";
            case GROUP_START -> "Group Start";
            case GROUP_END -> "Group End";
            case COMMENT_LINE -> "Comment Line";
            case ERROR -> "Error";
            case TERMINAL, NON_TERMINAL -> null;
        };
        String label = kind == null ? symbol.displayName() : symbol.displayName() + " (" + kind + ")";
        return lexeme.group()
                .map(group -> label + (group.isLineGroup() ? " in line comment" : " in block comment"))
                .orElse(label);
    }

    private static int widest(List<String[]> rows, int column) {
        return rows.stream().mapToInt(row -> row[column].length()).max().orElse(0);
    }

    private static String pad(String text, int width) {
        return text + " ".repeat(width - text.length());
    }
}
