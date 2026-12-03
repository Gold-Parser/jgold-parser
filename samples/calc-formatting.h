/* Calc 0.01 - generated 2026-12-03 00:28:12 by gold-parser-generator */
#ifndef calc-formatting_H
#define calc-formatting_H

/* Col with a column number pads the line with spaces up to that column, so values line up: */
enum Symbols {
    SYM_EOF                       = 0,  /* EOF */
    SYM_ERROR                     = 1,  /* Error */
    SYM_NUMBER                    = 2,  /* Number */
    SYM_WHITESPACE                = 3,  /* Whitespace */
    SYM_PLUS                      = 4,  /* '+' */
    SYM_MINUS                     = 5,  /* '-' */
    SYM_TIMES                     = 6,  /* '*' */
    SYM_DIV                       = 7,  /* '/' */
    SYM_LPAREN                    = 8,  /* '(' */
    SYM_RPAREN                    = 9,  /* ')' */
    SYM_ADDEXP                    = 10,  /* <Add Exp> */
    SYM_MULTEXP                   = 11,  /* <Mult Exp> */
    SYM_NEGATEEXP                 = 12,  /* <Negate Exp> */
    SYM_VALUE                     = 13   /* <Value> */
};

/* % is a literal percent sign: 100% done */
/* A name that is not a variable writes nothing: [] */
/* Braces are plain text: { } {{ }} {# #} */
#endif
