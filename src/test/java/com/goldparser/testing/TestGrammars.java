package com.goldparser.testing;

import com.goldparser.generator.GrammarCompiler;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.model.CompiledGrammar;

/** Small grammars shared by the feature tests. */
public final class TestGrammars {
    /** Arithmetic with {@code + - * /}, unary minus and parentheses. */
    public static final String CALC = """
            "Start Symbol" = <E>
            Number = {Digit}+
            <E> ::= <E> '+' <T> | <E> '-' <T> | <T>
            <T> ::= <T> '*' <F> | <T> '/' <F> | <F>
            <F> ::= '-' <F> | '(' <E> ')' | Number
            """;

    /** A list of {@code name = expression ;} statements. */
    public static final String STATEMENTS = """
            "Start Symbol" = <Stmts>
            Id = {Letter}+
            Number = {Digit}+
            <Stmts> ::= <Stmt> <Stmts> | <Stmt>
            <Stmt> ::= Id '=' <E> ';'
            <E> ::= <E> '+' <T> | <T>
            <T> ::= <T> '*' <F> | <F>
            <F> ::= '(' <E> ')' | Number | Id
            """;

    /** One statement, {@code name = number ;}, in which {@code ;} is the only thing that can follow a number. */
    public static final String ASSIGNMENT = """
            "Start Symbol" = <S>
            Id = {Letter}+
            Number = {Digit}+
            <S> ::= Id '=' Number ';'
            """;

    /** Double-quoted text that may span lines, plus words. */
    public static final String TEXT = """
            "Start Symbol" = <Items>
            {Text Char} = {Printable} + {LF} + {CR} - ["]
            Text = '"' {Text Char}* '"'
            Word = {Letter}+
            <Items> ::= <Item> <Items> | <Item>
            <Item> ::= Text | Word
            """;

    /** A grammar whose start symbol may be empty. */
    public static final String NULLABLE = """
            "Start Symbol" = <List>
            <List> ::= 'a' <List> | <>
            """;

    private TestGrammars() { }

    /** @return the compiled form of {@code grm} */
    public static CompiledGrammar compile(String grm) {
        return GrammarCompiler.withDefaults().compile(new MetaLanguageParser().parse(grm));
    }
}
