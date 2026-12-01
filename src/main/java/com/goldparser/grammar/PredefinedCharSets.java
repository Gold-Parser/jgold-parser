package com.goldparser.grammar;

import com.goldparser.model.CharSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** The GOLD pre-defined character sets ({Letter}, {Digit}, {Printable}, ...). Names are case-insensitive. */
public final class PredefinedCharSets {
    private static final Map<String, CharSet> SETS = new HashMap<>();
    private static final java.util.List<String> NAMES = new java.util.ArrayList<>();

    static {
        // Constants
        put("HT", CharSet.ofChar(0x09));
        put("LF", CharSet.ofChar(0x0A));
        put("VT", CharSet.ofChar(0x0B));
        put("FF", CharSet.ofChar(0x0C));
        put("CR", CharSet.ofChar(0x0D));
        put("Space", CharSet.ofChar(0x20));
        put("NBSP", CharSet.ofChar(0xA0));
        put("LS", CharSet.ofChar(0x2028));
        put("PS", CharSet.ofChar(0x2029));

        // Common Character Sets
        put("Number", CharSet.range('0', '9'));
        put("Digit", CharSet.range('0', '9'));
        put("Letter", CharSet.ofRanges('A', 'Z', 'a', 'z'));
        put("AlphaNumeric", CharSet.ofRanges('0', '9', 'A', 'Z', 'a', 'z'));
        put("Printable", CharSet.ofRanges(0x20, 0x7E, 0xA0, 0xA0));
        put("Letter Extended", CharSet.ofRanges(0xC0, 0xD6, 0xD8, 0xF6, 0xF8, 0xFF));
        put("Printable Extended", CharSet.range(0xA1, 0xFF));
        put("Whitespace", CharSet.ofRanges(0x09, 0x0D, 0x20, 0x20, 0xA0, 0xA0));

        // Useful
        put("All Latin", CharSet.ofRanges('A', 'Z', 'a', 'z', 0xAA, 0xAA, 0xB5, 0xB5, 0xBA, 0xBA, 0xC0, 0xD6,
                0xD8, 0xF6, 0xF8, 0x24F, 0x1E00, 0x1EFF, 0x2C60, 0x2C7F, 0xA720, 0xA7FF));
        put("All Printable", CharSet.ofRanges(0x20, 0x7F, 0xA0, 0x200A, 0x2010, 0x2027, 0x202F, 0x205F,
                0x2065, 0x2069, 0x2070, 0xD7FF, 0xE000, 0xFEFE, 0xFF00, 0xFFEF));
        put("All Space", CharSet.ofRanges(0x20, 0x20, 0xA0, 0xA0, 0x1680, 0x1680, 0x180E, 0x180E,
                0x2000, 0x200A, 0x202F, 0x202F, 0x205F, 0x205F, 0x3000, 0x3000));
        put("All Newline", CharSet.ofRanges(0x0A, 0x0A, 0x0D, 0x0D, 0x2028, 0x2029));
        put("All Whitespace", CharSet.ofRanges(0x09, 0x0D, 0x20, 0x20, 0x85, 0x85, 0xA0, 0xA0, 0x1680, 0x1680,
                0x180E, 0x180E, 0x2000, 0x200A, 0x2028, 0x2029, 0x202F, 0x202F, 0x205F, 0x205F, 0x3000, 0x3000));

        // Unicode Blocks
        put("Basic Latin", CharSet.range(0x00, 0x7F));
        put("Latin-1 Supplement", CharSet.range(0x80, 0xFF));
        put("Latin Extended-A", CharSet.range(0x0100, 0x017F));
        put("Latin Extended-B", CharSet.range(0x0180, 0x024F));
        put("IPA Extensions", CharSet.range(0x0250, 0x02AF));
        put("Spacing Modifier Letters", CharSet.range(0x02B0, 0x02FF));
        put("Combining Diacritical Marks", CharSet.range(0x0300, 0x036F));
        put("Greek and Coptic", CharSet.range(0x0370, 0x03FF));
        put("Cyrillic", CharSet.range(0x0400, 0x04FF));
        put("Cyrillic Supplement", CharSet.range(0x0500, 0x052F));
        put("Armenian", CharSet.range(0x0530, 0x058F));
        put("Hebrew", CharSet.range(0x0590, 0x05FF));
        put("Arabic", CharSet.range(0x0600, 0x06FF));
        put("Syriac", CharSet.range(0x0700, 0x074F));
        put("Arabic Supplement", CharSet.range(0x0750, 0x077F));
        put("Thaana", CharSet.range(0x0780, 0x07BF));
        put("NKo", CharSet.range(0x07C0, 0x07FF));
        put("Samaritan", CharSet.range(0x0800, 0x083F));
        put("Devanagari", CharSet.range(0x0900, 0x097F));
        put("Bengali", CharSet.range(0x0980, 0x09FF));
        put("Gurmukhi", CharSet.range(0x0A00, 0x0A7F));
        put("Gujarati", CharSet.range(0x0A80, 0x0AFF));
        put("Oriya", CharSet.range(0x0B00, 0x0B7F));
        put("Tamil", CharSet.range(0x0B80, 0x0BFF));
        put("Telugu", CharSet.range(0x0C00, 0x0C7F));
        put("Kannada", CharSet.range(0x0C80, 0x0CFF));
        put("Malayalam", CharSet.range(0x0D00, 0x0D7F));
        put("Sinhala", CharSet.range(0x0D80, 0x0DFF));
        put("Thai", CharSet.range(0x0E00, 0x0E7F));
        put("Lao", CharSet.range(0x0E80, 0x0EFF));
        put("Tibetan", CharSet.range(0x0F00, 0x0FFF));
        put("Myanmar", CharSet.range(0x1000, 0x109F));
        put("Georgian", CharSet.range(0x10A0, 0x10FF));
        put("Hangul Jamo", CharSet.range(0x1100, 0x11FF));
        put("Ethiopic", CharSet.range(0x1200, 0x137F));
        put("Ethiopic Supplement", CharSet.range(0x1380, 0x139F));
        put("Cherokee", CharSet.range(0x13A0, 0x13FF));
        put("Unified Canadian Aboriginal Syllabics", CharSet.range(0x1400, 0x167F));
        put("Ogham", CharSet.range(0x1680, 0x169F));
        put("Runic", CharSet.range(0x16A0, 0x16FF));
        put("Tagalog", CharSet.range(0x1700, 0x171F));
        put("Hanunoo", CharSet.range(0x1720, 0x173F));
        put("Buhid", CharSet.range(0x1740, 0x175F));
        put("Tagbanwa", CharSet.range(0x1760, 0x177F));
        put("Khmer", CharSet.range(0x1780, 0x17FF));
        put("Mongolian", CharSet.range(0x1800, 0x18AF));
        put("Unified Canadian Aboriginal Syllabics Extended", CharSet.range(0x18B0, 0x18FF));
        put("Limbu", CharSet.range(0x1900, 0x194F));
        put("Tai Le", CharSet.range(0x1950, 0x197F));
        put("New Tai Lue", CharSet.range(0x1980, 0x19DF));
        put("Khmer Symbols", CharSet.range(0x19E0, 0x19FF));
        put("Buginese", CharSet.range(0x1A00, 0x1A1F));
        put("Tai Tham", CharSet.range(0x1A20, 0x1AAF));
        put("Balinese", CharSet.range(0x1B00, 0x1B7F));
        put("Sundanese", CharSet.range(0x1B80, 0x1BBF));
        put("Lepcha", CharSet.range(0x1C00, 0x1C4F));
        put("Ol Chiki", CharSet.range(0x1C50, 0x1C7F));
        put("Vedic Extensions", CharSet.range(0x1CD0, 0x1CFF));
        put("Phonetic Extensions", CharSet.range(0x1D00, 0x1D7F));
        put("Phonetic Extensions Supplement", CharSet.range(0x1D80, 0x1DBF));
        put("Combining Diacritical Marks Supplement", CharSet.range(0x1DC0, 0x1DFF));
        put("Latin Extended Additional", CharSet.range(0x1E00, 0x1EFF));
        put("Greek Extended", CharSet.range(0x1F00, 0x1FFF));
        put("General Punctuation", CharSet.range(0x2000, 0x206F));
        put("Superscripts and Subscripts", CharSet.range(0x2070, 0x209F));
        put("Currency Symbols", CharSet.range(0x20A0, 0x20CF));
        put("Combining Diacritical Marks for Symbols", CharSet.range(0x20D0, 0x20FF));
        put("Letterlike Symbols", CharSet.range(0x2100, 0x214F));
        put("Number Forms", CharSet.range(0x2150, 0x218F));
        put("Arrows", CharSet.range(0x2190, 0x21FF));
        put("Mathematical Operators", CharSet.range(0x2200, 0x22FF));
        put("Miscellaneous Technical", CharSet.range(0x2300, 0x23FF));
        put("Control Pictures", CharSet.range(0x2400, 0x243F));
        put("Optical Character Recognition", CharSet.range(0x2440, 0x245F));
        put("Enclosed Alphanumerics", CharSet.range(0x2460, 0x24FF));
        put("Box Drawing", CharSet.range(0x2500, 0x257F));
        put("Block Elements", CharSet.range(0x2580, 0x259F));
        put("Geometric Shapes", CharSet.range(0x25A0, 0x25FF));
        put("Miscellaneous Symbols", CharSet.range(0x2600, 0x26FF));
        put("Dingbats", CharSet.range(0x2700, 0x27BF));
        put("Miscellaneous Mathematical Symbols-A", CharSet.range(0x27C0, 0x27EF));
        put("Supplemental Arrows-A", CharSet.range(0x27F0, 0x27FF));
        put("Braille Patterns", CharSet.range(0x2800, 0x28FF));
        put("Supplemental Arrows-B", CharSet.range(0x2900, 0x297F));
        put("Miscellaneous Mathematical Symbols-B", CharSet.range(0x2980, 0x29FF));
        put("Supplemental Mathematical Operators", CharSet.range(0x2A00, 0x2AFF));
        put("Miscellaneous Symbols and Arrows", CharSet.range(0x2B00, 0x2BFF));
        put("Glagolitic", CharSet.range(0x2C00, 0x2C5F));
        put("Latin Extended-C", CharSet.range(0x2C60, 0x2C7F));
        put("Coptic", CharSet.range(0x2C80, 0x2CFF));
        put("Georgian Supplement", CharSet.range(0x2D00, 0x2D2F));
        put("Tifinagh", CharSet.range(0x2D30, 0x2D7F));
        put("Ethiopic Extended", CharSet.range(0x2D80, 0x2DDF));
        put("Cyrillic Extended-A", CharSet.range(0x2DE0, 0x2DFF));
        put("Supplemental Punctuation", CharSet.range(0x2E00, 0x2E7F));
        put("CJK Radicals Supplement", CharSet.range(0x2E80, 0x2EFF));
        put("Kangxi Radicals", CharSet.range(0x2F00, 0x2FDF));
        put("Ideographic Description Characters", CharSet.range(0x2FF0, 0x2FFF));
        put("CJK Symbols and Punctuation", CharSet.range(0x3000, 0x303F));
        put("Hiragana", CharSet.range(0x3040, 0x309F));
        put("Katakana", CharSet.range(0x30A0, 0x30FF));
        put("Bopomofo", CharSet.range(0x3100, 0x312F));
        put("Hangul Compatibility Jamo", CharSet.range(0x3130, 0x318F));
        put("Kanbun", CharSet.range(0x3190, 0x319F));
        put("Bopomofo Extended", CharSet.range(0x31A0, 0x31BF));
        put("CJK Strokes", CharSet.range(0x31C0, 0x31EF));
        put("Katakana Phonetic Extensions", CharSet.range(0x31F0, 0x31FF));
        put("Enclosed CJK Letters and Months", CharSet.range(0x3200, 0x32FF));
        put("CJK Compatibility", CharSet.range(0x3300, 0x33FF));
        put("CJK Unified Ideographs Extension A", CharSet.range(0x3400, 0x4DBF));
        put("Yijing Hexagram Symbols", CharSet.range(0x4DC0, 0x4DFF));
        put("CJK Unified Ideographs", CharSet.range(0x4E00, 0x9FFF));
        put("Yi Syllables", CharSet.range(0xA000, 0xA48F));
        put("Yi Radicals", CharSet.range(0xA490, 0xA4CF));
        put("Lisu", CharSet.range(0xA4D0, 0xA4FF));
        put("Vai", CharSet.range(0xA500, 0xA63F));
        put("Cyrillic Extended-B", CharSet.range(0xA640, 0xA69F));
        put("Bamum", CharSet.range(0xA6A0, 0xA6FF));
        put("Modifier Tone Letters", CharSet.range(0xA700, 0xA71F));
        put("Latin Extended-D", CharSet.range(0xA720, 0xA7FF));
        put("Syloti Nagri", CharSet.range(0xA800, 0xA82F));
        put("Common Indic Number Forms", CharSet.range(0xA830, 0xA83F));
        put("Phags-pa", CharSet.range(0xA840, 0xA87F));
        put("Saurashtra", CharSet.range(0xA880, 0xA8DF));
        put("Devanagari Extended", CharSet.range(0xA8E0, 0xA8FF));
        put("Kayah Li", CharSet.range(0xA900, 0xA92F));
        put("Rejang", CharSet.range(0xA930, 0xA95F));
        put("Hangul Jamo Extended-A", CharSet.range(0xA960, 0xA97F));
        put("Javanese", CharSet.range(0xA980, 0xA9DF));
        put("Cham", CharSet.range(0xAA00, 0xAA5F));
        put("Myanmar Extended-A", CharSet.range(0xAA60, 0xAA7F));
        put("Tai Viet", CharSet.range(0xAA80, 0xAADF));
        put("Meetei Mayek", CharSet.range(0xABC0, 0xABFF));
        put("Hangul Syllables", CharSet.range(0xAC00, 0xD7AF));
        put("Hangul Jamo Extended-B", CharSet.range(0xD7B0, 0xD7FF));
        put("Private Use Area", CharSet.range(0xE000, 0xF8FF));
        put("CJK Compatibility Ideographs", CharSet.range(0xF900, 0xFAFF));
        put("Alphabetic Presentation Forms", CharSet.range(0xFB00, 0xFB4F));
        put("Arabic Presentation Forms-A", CharSet.range(0xFB50, 0xFDFF));
        put("Variation Selectors", CharSet.range(0xFE00, 0xFE0F));
        put("Vertical Forms", CharSet.range(0xFE10, 0xFE1F));
        put("Combining Half Marks", CharSet.range(0xFE20, 0xFE2F));
        put("CJK Compatibility Forms", CharSet.range(0xFE30, 0xFE4F));
        put("Small Form Variants", CharSet.range(0xFE50, 0xFE6F));
        put("Arabic Presentation Forms-B", CharSet.range(0xFE70, 0xFEFF));
        put("Halfwidth and Fullwidth Forms", CharSet.range(0xFF00, 0xFFEF));

        // Miscellaneous Character Sets
        put("All Valid", CharSet.ofRanges(0x01, 0xD7FF, 0xE000, 0xFFEF));
        put("ANSI Mapped", CharSet.ofRanges(0x0152, 0x0153, 0x0160, 0x0161, 0x0178, 0x0178, 0x017D, 0x017E,
                0x0192, 0x0192, 0x02C6, 0x02C6, 0x02DC, 0x02DC, 0x2013, 0x2014, 0x2018, 0x201A, 0x201C, 0x201E,
                0x2020, 0x2022, 0x2026, 0x2026, 0x2030, 0x2030, 0x2039, 0x203A, 0x20AC, 0x20AC, 0x2122, 0x2122));
        put("ANSI Printable", CharSet.ofRanges(0x20, 0x7E, 0xA0, 0xFF));
        put("Control Codes", CharSet.ofRanges(0x00, 0x1F, 0x7F, 0x9F));
        put("Euro Sign", CharSet.ofChar(0x20AC));
        put("Formatting", CharSet.ofRanges(0x200B, 0x200F, 0x202A, 0x202E, 0x2060, 0x2064, 0x206A, 0x206F,
                0xFEFF, 0xFEFF, 0xFFF9, 0xFFFB));
        SETS.put("all letters", lettersOfBmp());
    }

    private PredefinedCharSets() {
    }

    private static void put(String name, CharSet set) {
        NAMES.add(name);
        SETS.put(name.toLowerCase(Locale.ROOT), set);
    }

    private static CharSet lettersOfBmp() {
        java.util.List<CharSet.Range> ranges = new java.util.ArrayList<>();
        int start = -1;
        for (int c = 0; c <= CharSet.MAX_CHAR + 1; c++) {
            boolean in = c <= CharSet.MAX_CHAR && !(c >= 0xD800 && c <= 0xDFFF) && Character.isLetter(c);
            if (in && start < 0) {
                start = c;
            } else if (!in && start >= 0) {
                ranges.add(new CharSet.Range(start, c - 1));
                start = -1;
            }
        }
        return new CharSet(ranges);
    }

    /**
     * @param name set name, case-insensitive, without braces
     * @return the predefined set, if one exists
     */
    public static Optional<CharSet> find(String name) {
        return Optional.ofNullable(SETS.get(name.trim().toLowerCase(Locale.ROOT)));
    }

    /** @return the names of the predefined sets as GOLD spells them, in documentation order */
    public static java.util.List<String> names() {
        return java.util.List.copyOf(NAMES);
    }
}
