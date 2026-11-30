package com.goldparser.cli.inspect;

import com.goldparser.cli.CommandLineRunner;

/** The help text of the {@code inspect} command. */
final class InspectHelp {
    private static final String TEXT = """
                Dump every record of a GOLD Parser v1.0 or v5.0 file as a tree.

                Usage:

                  %s inspect [options] <inputfile>.cgt|egt [options]
                  %s inspect grammar.cgt                  tree on screen
                  %s inspect grammar.egt -o grammar.txt   tree in a UTF-8 file
                  %s inspect grammar.egt --group --raw --ascii
                  %s inspect a.cgt --diff b.cgt           only the differences

                Options:
                  -o, --out <filename>  Write the tree to this UTF-8 file instead of the screen
                  --no-filename       Don't include the filename in the dump
                  --group             group records by type instead of file order
                  --raw               also show every raw field value of each record
                  --no-resolve        show bare indices instead of names
                  --ascii             draw the tree with plain ASCII characters
                  --diff FILE2        compare file.cgt (A) with FILE2 (B) and dump only
                                      the differences, as a tree
                  --diff-index        with --diff: match records by their index instead
                                      of by name
                  -p, --parameters    cgt parameters| egt properties
                  -s, --symbols       all symbols with their type
                  -t, --terminals     terminals
                  -n, --nonterminals  nonterminals, with their rule counts
                  -g, --groups        Lexical groups (Only valid in EGT files)
                  -r, --rules         rules (productions)
                  -d, --dfa           DFA (lexer) states, with the character sets
                  -l, --lalr          LALR (parser) states
                  -f, --flags         single-lexeme terminals, rule simplification flags
                  -c, --check         integrity check (dangling indices, EOF/Error symbols ...)
                  -a, --all           all sections above except --summary
                  --summary           file, header and a count of each table

                  Without any of the section options everything is shown, including --summary.

                  --state N           with --dfa / --lalr: only state number N
                  --full              do not shorten long character-set lists
                  --check-all         with --check: list every finding, not 25 per kind
                  -h, --help, /?      show this help

                Exit code (dump): 0 = whole file parsed, 1 = parsing stopped early (the
                partial tree is still printed), 2 = usage error or unreadable file.
                Exit code (--diff): 0 = no differences, 1 = differences found or a file
                stopped parsing early, 2 = usage error or unreadable file.

                --diff marks records only in B with [+], only in A with [-], and
                records that differ with [~] (lines: - from A, + from B).
                By default records are matched by name (symbols by name + type, rules by
                their text, character sets by their ranges, parameters by name); DFA and
                LALR states are matched by state number. --diff-index matches every
                record by its index instead.
                """;

    private InspectHelp() { }

    /** @return the help text with the program name filled in */
    static String text() {
        return TEXT.replace("%s", CommandLineRunner.PROGRAM);
    }
}
