package com.goldparser.template;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Name handling shared by the template engines.
 *
 * <p>{@link #identifier(String, boolean)} is GOLD Builder's own conversion of a grammar name into the text that
 * constant names are made of (the original {@code ToIdentifier}); {@link #split(String)} finds the words of a name
 * for the Pebble naming filters.
 */
public final class NameWords {

    /** Boundaries inside a word: {@code aB} (lower or digit, then upper) and {@code ABc} (upper run, then a new word). */
    private static final Pattern CAMEL_BOUNDARY =
            Pattern.compile("(?<=[\\p{Ll}\\p{Nd}])(?=\\p{Lu})|(?<=\\p{Lu})(?=\\p{Lu}\\p{Ll})");

    private NameWords() { }

    /**
     * GOLD's names for punctuation characters ({@code CharNameShort} in the original source). Any other character
     * stands for itself.
     *
     * @param c a character
     * @return its name, e.g. {@code "Plus"} for {@code '+'}, or the character as text
     */
    public static String charName(char c) {
        switch (c) {
            case ' ': return "Space";
            case '!': return "Exclam";
            case '"': return "Quote";
            case '#': return "Num";
            case '$': return "Dollar";
            case '%': return "Percent";
            case '&': return "Amp";
            case '\'': return "Apost";
            case '(': return "LParen";
            case ')': return "RParen";
            case '*': return "Times";
            case '+': return "Plus";
            case ',': return "Comma";
            case '-': return "Minus";
            case '.': return "Dot";
            case '/': return "Div";
            case ':': return "Colon";
            case ';': return "Semi";
            case '>': return "Gt";
            case '=': return "Eq";
            case '<': return "Lt";
            case '?': return "Question";
            case '@': return "At";
            case '[': return "LBracket";
            case '\\': return "Backslash";
            case ']': return "RBracket";
            case '^': return "Caret";
            case '_': return "UScore";
            case '`': return "Accent";
            case '{': return "LBrace";
            case '|': return "Pipe";
            case '}': return "RBrace";
            case '~': return "Tilde";
            default: return String.valueOf(c);
        }
    }

    /**
     * GOLD's conversion of a grammar name into identifier text, before any letter case is applied:
     * ASCII letters, digits and underscores stay; spaces disappear; every other character is replaced by its
     * {@linkplain #charName name}, so {@code "<="} becomes {@code "LtEq"} and {@code "Add Exp"} becomes
     * {@code "AddExp"}. The first character is never a space (the label is trimmed). A first character that is not
     * a letter, digit or underscore is also replaced by its name; an underscore is kept.
     *
     * @param label        a symbol name
     * @param removeDashes {@code true} to drop hyphens instead of naming them (GOLD does this for rule heads)
     * @return the identifier text; empty for a blank label
     */
    public static String identifier(String label, boolean removeDashes) {
        String text = label.strip();
        if (text.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(isIdentifierChar(text.charAt(0)) ? String.valueOf(text.charAt(0)) : charName(text.charAt(0)));
        for (int i = 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isIdentifierChar(c)) {
                sb.append(c);
            } else if (c == '-' && removeDashes) {
                continue;
            } else if (c != ' ') {
                sb.append(charName(c));
            }
        }
        return sb.toString();
    }

    private static boolean isIdentifierChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
    }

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
     * Spells out punctuation with {@link #charName}: {@code "<="} gives {@code "LtEq"}. Whitespace is skipped.
     *
     * @param punctuation text without letters or digits
     * @return a single word
     */
    public static String spellOut(String punctuation) {
        StringBuilder sb = new StringBuilder();
        for (char c : punctuation.toCharArray()) {
            if (!Character.isWhitespace(c)) {
                sb.append(charName(c));
            }
        }
        return sb.toString();
    }

    /** @return {@code text} in lower case without regard to the default locale */
    static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
