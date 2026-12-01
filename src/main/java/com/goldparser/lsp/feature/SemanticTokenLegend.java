package com.goldparser.lsp.feature;

import java.util.List;

/** The token types and modifiers the server uses; clients map them to colours (see docs/lsp.md). */
public final class SemanticTokenLegend {
    /** Nonterminals. */
    public static final int TYPE = 0;
    /** Declared terminals. */
    public static final int ENUM_MEMBER = 1;
    /** Character sets. */
    public static final int STRUCT = 2;
    /** Parameter names. */
    public static final int PROPERTY = 3;
    /** Quoted literals. */
    public static final int STRING = 4;
    /** Set literals {@code [abc]}. */
    public static final int REGEXP = 5;
    /** Character codes. */
    public static final int NUMBER = 6;
    /** {@code ::= = | + - ( ) * ?}. */
    public static final int OPERATOR = 7;
    /** Comments. */
    public static final int COMMENT = 8;
    /** Bare words in rules (implicit literals) and attribute values. */
    public static final int KEYWORD = 9;
    /** Attribute names. */
    public static final int PARAMETER = 10;

    /** Modifier bit: the name is defined here. */
    public static final int DECLARATION = 1;
    /** Modifier bit: a predefined set. */
    public static final int DEFAULT_LIBRARY = 2;

    /** @return the token types, indexed by the constants above */
    public static List<String> types() {
        return List.of("type", "enumMember", "struct", "property", "string", "regexp", "number", "operator",
                "comment", "keyword", "parameter");
    }

    /** @return the token modifiers, indexed by bit */
    public static List<String> modifiers() {
        return List.of("declaration", "defaultLibrary");
    }

    private SemanticTokenLegend() { }
}
