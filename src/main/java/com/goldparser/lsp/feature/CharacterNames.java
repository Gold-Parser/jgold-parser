package com.goldparser.lsp.feature;

import com.goldparser.model.CharSet;
import java.util.ArrayList;
import java.util.List;

/** Describes characters by their codes, for the hover over sets and character codes. */
final class CharacterNames {
    private static final int LISTED = 16;

    private CharacterNames() { }

    /** @return {@code 'A' · U+0041 · 65}; a character that does not print is named instead */
    static String describe(int c) {
        String shown;
        if (c > 0x20 && c != 0x7F && !Character.isISOControl(c) && Character.isDefined(c)
                && !Character.isWhitespace(c) && !Character.isSurrogate((char) c)) {
            shown = "'" + new String(Character.toChars(c)).replace("`", "\\`") + "'";
        } else {
            String name = c <= 0xFFFF ? Character.getName(c) : null;
            shown = name == null ? "control" : name.toLowerCase(java.util.Locale.ROOT);
        }
        return String.format("`%s` · U+%04X · %d", shown, c, c);
    }

    /** @return a bullet list of the first characters of a set, with a line for the rest */
    static String list(CharSet set) {
        List<String> lines = new ArrayList<>();
        int shown = 0;
        outer:
        for (CharSet.Range r : set.ranges()) {
            for (int c = r.lo(); c <= r.hi(); c++) {
                if (shown == LISTED) {
                    break outer;
                }
                lines.add("- " + describe(c));
                shown++;
            }
        }
        if (set.size() > shown) {
            lines.add("- … and " + (set.size() - shown) + " more");
        }
        return String.join("\n", lines);
    }
}
