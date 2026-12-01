package com.goldparser.lsp.analysis;

/** What a definition of a grammar is. */
public enum StatementKind {
    /** {@code "Name" = value}. */
    PARAMETER,
    /** {@code {Name} = set expression}. */
    SET,
    /** {@code Name = regular expression}. */
    TERMINAL,
    /** {@code <Name> ::= symbols | symbols}. */
    RULE,
    /** {@code Name @= { attributes }}. */
    ATTRIBUTE,
    /** Anything else; the parser reports it. */
    UNKNOWN
}
