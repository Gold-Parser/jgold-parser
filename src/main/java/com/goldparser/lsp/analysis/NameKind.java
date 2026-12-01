package com.goldparser.lsp.analysis;

/** The things of a grammar that have a name. */
public enum NameKind {
    /** {@code <Name>}, defined by rules. */
    NONTERMINAL,
    /** A terminal (or a lexical group's terminal) defined by {@code Name = ...}, or an implicit literal. */
    TERMINAL,
    /** {@code {Name}}, a character set. */
    SET,
    /** {@code "Name"}, a grammar parameter such as {@code "Start Symbol"}. */
    PARAMETER
}
