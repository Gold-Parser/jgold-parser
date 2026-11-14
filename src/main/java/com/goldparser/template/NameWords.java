package com.goldparser.template;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Splits grammar and identifier names into words, the common basis of every naming convention the template
 * engines offer. {@code "Add Exp"}, {@code "addExp"}, {@code "add_exp"} and {@code "HTTPServer"} become
 * {@code [Add, Exp]}, {@code [add, Exp]}, {@code [add, exp]} and {@code [HTTP, Server]}; a name made only of
 * punctuation is spelled out as one word ({@code "+"} is {@code [Plus]}, {@code "<="} is {@code [Lteq]}).
 */
public final class NameWords {
    private static final Map<Character, String> PUNCTUATION = Map.ofEntries(
            Map.entry('!', "Exclam"), Map.entry('"', "Quote"), Map.entry('#', "Num"), Map.entry('$', "Dollar"),
            Map.entry('%', "Percent"), Map.entry('&', "Amp"), Map.entry('\'', "Apos"), Map.entry('(', "Lparen"),
            Map.entry(')', "Rparen"), Map.entry('*', "Times"), Map.entry('+', "Plus"), Map.entry(',', "Comma"),
            Map.entry('-', "Minus"), Map.entry('.', "Dot"), Map.entry('/', "Div"), Map.entry(':', "Colon"),
            Map.entry(';', "Semi"), Map.entry('<', "Lt"), Map.entry('=', "Eq"), Map.entry('>', "Gt"),
            Map.entry('?', "Question"), Map.entry('@', "At"), Map.entry('[', "Lbracket"),
            Map.entry(']', "Rbracket"), Map.entry('\\', "Backslash"), Map.entry('^', "Caret"),
            Map.entry('_', "Underscore"), Map.entry('`', "Grave"), Map.entry('{', "Lbrace"),
            Map.entry('|', "Pipe"), Map.entry('}', "Rbrace"), Map.entry('~', "Tilde"));

    /** Boundaries inside a word: {@code aB} (lower or digit, then upper) and {@code ABc} (upper run, then a new word). */
    private static final Pattern CAMEL_BOUNDARY =
            Pattern.compile("(?<=[\\p{Ll}\\p{Nd}])(?=\\p{Lu})|(?<=\\p{Lu})(?=\\p{Lu}\\p{Ll})");

    private NameWords() { }

    /**
     * @param name any text, may be {@code null}
     * @return the words of the name, original letter case kept; empty for {@code null} or blank text
     */
    public static List<String> split(String name) {
        List<String> words = new ArrayList<>();
        if (name == null || name.isBlank()) {
            return words;
        }
        if (name.chars().noneMatch(Character::isLetterOrDigit)) {
            words.add(spellOut(name));
            return words;
        }
        for (String chunk : name.split("[^\\p{L}\\p{Nd}]+")) {
            for (String word : CAMEL_BOUNDARY.split(chunk)) {
                if (!word.isEmpty()) {
                    words.add(word);
                }
            }
        }
        return words;
    }

    /**
     * Spells out punctuation: the first character's name as is, later ones in lower case, so {@code "<="} gives
     * {@code "Lteq"}. Unknown characters become {@code X} plus their hexadecimal code.
     *
     * @param punctuation text without letters or digits
     * @return a single word
     */
    public static String spellOut(String punctuation) {
        StringBuilder sb = new StringBuilder();
        for (char c : punctuation.toCharArray()) {
            if (Character.isWhitespace(c)) {
                continue;
            }
            String word = PUNCTUATION.getOrDefault(c, "X" + Integer.toHexString(c));
            sb.append(sb.length() == 0 ? word : word.toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }
}
