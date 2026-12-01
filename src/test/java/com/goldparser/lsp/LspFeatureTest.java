package com.goldparser.lsp;

import static com.goldparser.lsp.LspTestSupport.apply;
import static com.goldparser.lsp.LspTestSupport.cursor;
import static com.goldparser.lsp.LspTestSupport.document;
import static com.goldparser.lsp.LspTestSupport.editsOf;
import static com.goldparser.lsp.LspTestSupport.labels;
import static com.goldparser.lsp.LspTestSupport.offsetOf;
import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.lsp.LspTestSupport.Cursor;
import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.FirstFollow;
import com.goldparser.lsp.analysis.TextSpan;
import com.goldparser.lsp.feature.CompletionFeature;
import com.goldparser.lsp.feature.DefinitionFeature;
import com.goldparser.lsp.feature.DiagnosticConverter;
import com.goldparser.lsp.feature.FormattingFeature;
import com.goldparser.lsp.feature.HoverFeature;
import com.goldparser.lsp.feature.QuickFixFeature;
import com.goldparser.lsp.feature.ReferencesFeature;
import com.goldparser.lsp.feature.RenameFeature;
import com.goldparser.lsp.feature.SemanticTokensFeature;
import com.goldparser.lsp.feature.SymbolFeature;
import com.goldparser.lsp.rpc.RpcException;
import com.goldparser.testing.MiniTest;
import java.util.List;
import java.util.Map;

/** The pure language features, without the protocol. */
public final class LspFeatureTest {
    private static final String CALC = """
            "Name" = 'Calc'
            "Start Symbol" = <Expr>

            {Digit19} = {Digit} - [0]
            Number = {Digit19}{Digit}*
            Id     = {Letter}+

            <Expr> ::= <Term> '+' <Expr>
                     | <Term>
            <Term> ::= Number | Id | '(' <Expr> ')'
            <Term> ::= <>
            """;

    private LspFeatureTest() { }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private static List<Object> actions(Document doc) {
        return QuickFixFeature.actions(doc, new TextSpan(0, doc.analysis().text().length()));
    }

    private static Map<String, Object> action(Document doc, String titlePart) {
        return actions(doc).stream().map(LspFeatureTest::map)
                .filter(a -> ((String) a.get("title")).contains(titlePart)).findFirst()
                .orElseThrow(() -> new AssertionError("no action '" + titlePart + "' in " + actions(doc)));
    }

    private static boolean compiles(String text) {
        try {
            new MetaLanguageParser().parse(text);
            return com.goldparser.lsp.analysis.GrammarChecker.check(text).stream()
                    .noneMatch(d -> d.severity() == com.goldparser.diagnostic.Severity.ERROR);
        } catch (GrammarSyntaxException e) {
            return false;
        }
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("lsp features");
        navigation(t);
        completion(t);
        quickFixes(t);
        hoverAndSymbols(t);
        diagnostics(t);
        return t.finish();
    }

    private static void navigation(MiniTest t) {
        t.test("definition of a nonterminal lists all its rules", () -> {
            Cursor c = cursor(CALC.replace("'(' <Expr> ')'", "'(' <Te$rm> ')'"));
            eq(2, DefinitionFeature.definition(c.doc(), c.offset()).size());
        });
        t.test("definition of a set and of a terminal", () -> {
            Cursor set = cursor(CALC.replace("Number = {Digit19}", "Number = {Digit$19}"));
            eq(1, DefinitionFeature.definition(set.doc(), set.offset()).size());
            Cursor terminal = cursor(CALC.replace("<Term> ::= Number", "<Term> ::= Num$ber"));
            eq(1, DefinitionFeature.definition(terminal.doc(), terminal.offset()).size());
        });
        t.test("a predefined set and a literal have no definition", () -> {
            Cursor c = cursor(CALC.replace("{Letter}", "{Let$ter}"));
            eq(0, DefinitionFeature.definition(c.doc(), c.offset()).size());
        });
        t.test("references list definitions and uses; includeDeclaration can leave definitions out", () -> {
            Cursor c = cursor(CALC.replace("<Term> ::= Number", "<Te$rm> ::= Number"));
            eq(4, ReferencesFeature.references(c.doc(), c.offset(), true).size());
            eq(2, ReferencesFeature.references(c.doc(), c.offset(), false).size());
        });
        t.test("rename changes every definition and use of a nonterminal", () -> {
            Cursor c = cursor(CALC.replace("<Expr> ::= <Term>", "<Ex$pr> ::= <Term>"));
            String result = apply(c.doc().analysis().text(), editsOf(RenameFeature.rename(c.doc(), c.offset(), "Sum")));
            check(result.contains("\"Start Symbol\" = <Sum>") && result.contains("<Sum> ::= <Term> '+' <Sum>")
                    && result.contains("'(' <Sum> ')'") && !result.contains("<Expr>"), result);
            check(compiles(result), "still compiles");
        });
        t.test("rename of a set and of a terminal; names stay in place, case-insensitive uses follow", () -> {
            Cursor set = cursor(CALC.replace("{Digit19} =", "{Digit$19} ="));
            check(apply(set.doc().analysis().text(), editsOf(RenameFeature.rename(set.doc(), set.offset(), "NonZero")))
                    .contains("Number = {NonZero}{Digit}*"), "set");
            Cursor term = cursor(CALC.replace("Id     =", "I$d     ="));
            check(apply(term.doc().analysis().text(), editsOf(RenameFeature.rename(term.doc(), term.offset(), "Name")))
                    .contains("<Term> ::= Number | Name |"), "terminal");
        });
        t.test("prepareRename answers the range, or null for built-ins, literals and parameters", () -> {
            Cursor ok = cursor(CALC.replace("<Expr> ::= <Term>", "<Ex$pr> ::= <Term>"));
            eq("Expr", RenameFeature.prepare(ok.doc(), ok.offset()).get("placeholder"));
            Cursor builtIn = cursor(CALC.replace("{Letter}", "{Let$ter}"));
            eq(null, RenameFeature.prepare(builtIn.doc(), builtIn.offset()));
            Cursor literal = cursor(CALC.replace("'+'", "'$+'"));
            eq(null, RenameFeature.prepare(literal.doc(), literal.offset()));
            Cursor parameter = cursor(CALC.replace("\"Name\"", "\"Na$me\""));
            eq(null, RenameFeature.prepare(parameter.doc(), parameter.offset()));
        });
        t.test("rename refuses a name that exists and one that is not valid", () -> {
            Cursor c = cursor(CALC.replace("<Expr> ::= <Term>", "<Ex$pr> ::= <Term>"));
            for (String bad : new String[] {"Term", "A>B", "", "x\ny"}) {
                try {
                    RenameFeature.rename(c.doc(), c.offset(), bad);
                    check(false, "accepted '" + bad + "'");
                } catch (RpcException expected) {
                    // fine
                }
            }
        });
    }

    private static void completion(MiniTest t) {
        t.test("after < the nonterminals are offered, and > is added", () -> {
            Cursor c = cursor(CALC + "<Other> ::= <T$\n");
            List<Object> items = CompletionFeature.complete(c.doc(), c.offset());
            check(labels(items).containsAll(List.of("Expr", "Term")), labels(items).toString());
            eq("Term>", map(map(items.stream().filter(i -> map(i).get("label").equals("Term")).findFirst().get())
                    .get("textEdit")).get("newText"));
        });
        t.test("inside {} of a terminal the sets of the grammar and the predefined sets are offered", () -> {
            Cursor c = cursor(CALC + "Word = {Le$}+\n");
            List<String> labels = labels(CompletionFeature.complete(c.doc(), c.offset()));
            check(labels.contains("Digit19") && labels.contains("Letter") && labels.contains("Printable"),
                    labels.toString());
        });
        t.test("a rule body offers nonterminals and terminals", () -> {
            Cursor c = cursor(CALC + "<Other> ::= $\n");
            List<String> labels = labels(CompletionFeature.complete(c.doc(), c.offset()));
            check(labels.contains("<Expr>") && labels.contains("Number") && labels.contains("Id"), labels.toString());
        });
        t.test("parameter names and values", () -> {
            Cursor name = cursor("\"Cas$\n");
            check(labels(CompletionFeature.complete(name.doc(), name.offset())).contains("Case Sensitive"), "name");
            Cursor value = cursor("\"Case Sensitive\" = '$\n");
            eq(List.of("True", "False"), labels(CompletionFeature.complete(value.doc(), value.offset())));
            Cursor start = cursor(CALC.replace("\"Start Symbol\" = <Expr>", "\"Start Symbol\" = $"));
            check(labels(CompletionFeature.complete(start.doc(), start.offset())).contains("<Expr>"), "start symbol");
        });
        t.test("attribute names and values, for terminals and for groups", () -> {
            Cursor key = cursor(CALC + "Id @= { $ }\n");
            eq(List.of("Source", "Type"), labels(CompletionFeature.complete(key.doc(), key.offset())));
            Cursor value = cursor(CALC + "Id @= { Type = $ }\n");
            eq(List.of("Content", "Noise"), labels(CompletionFeature.complete(value.doc(), value.offset())));
            Cursor group = cursor(CALC + "Comment Start = '/*'\nComment End = '*/'\nComment @= { $ }\n");
            eq(List.of("Advance", "Ending", "Nesting"), labels(CompletionFeature.complete(group.doc(), group.offset())));
        });
        t.test("at the start of a line the templates are offered; nothing inside a literal", () -> {
            Cursor start = cursor(CALC + "$\n");
            check(labels(CompletionFeature.complete(start.doc(), start.offset())).contains("<Rule> ::="), "start");
            Cursor quote = cursor(CALC.replace("'+'", "'$+'"));
            eq(0, CompletionFeature.complete(quote.doc(), quote.offset()).size());
        });
    }

    private static void quickFixes(MiniTest t) {
        t.test("an undefined nonterminal: change to a similar name, or define it", () -> {
            Document doc = document(CALC.replace("<Term> ::= <>", "<Fact> ::= <Trm>"));
            String changed = apply(doc.analysis().text(), editsOf(action(doc, "Change to `<Term>`").get("edit")));
            check(changed.contains("<Fact> ::= <Term>"), changed);
            String defined = apply(doc.analysis().text(), editsOf(action(doc, "Define rule `<Trm>`").get("edit")));
            check(defined.endsWith("<Trm> ::= <>\n") && compiles(defined.replace("<Fact> ::= <Trm>",
                    "<Fact> ::= <Trm>")), defined);
        });
        t.test("an undefined set: change to a similar one, or define it above", () -> {
            Document doc = document(CALC.replace("Id     = {Letter}+", "Id     = {Letr}+"));
            check(apply(doc.analysis().text(), editsOf(action(doc, "Change to `{Letter}`").get("edit")))
                    .contains("Id     = {Letter}+"), "change");
            String defined = apply(doc.analysis().text(), editsOf(action(doc, "Define set `{Letr}`").get("edit")));
            check(defined.contains("{Letr} = []\nId"), defined);
            check(compiles(defined), "compiles");
        });
        t.test("the start symbol: an undefined one is replaced, a missing one is added", () -> {
            Document undefined = document(CALC.replace("\"Start Symbol\" = <Expr>", "\"Start Symbol\" = <Exp>"));
            check(apply(undefined.analysis().text(), editsOf(action(undefined, "`<Expr>`").get("edit")))
                    .contains("\"Start Symbol\" = <Expr>"), "replace");
            Document missing = document(CALC.replace("\"Start Symbol\" = <Expr>\n", ""));
            String added = apply(missing.analysis().text(), editsOf(action(missing, "Set the start symbol").get("edit")));
            check(added.contains("\"Start Symbol\" = <Expr>\n\n<Expr> ::="), added);
            check(compiles(added), "compiles");
        });
        t.test("a missing = is inserted where the grammar parser says", () -> {
            Document doc = document("\"Name\" 'Demo'\n\"Start Symbol\" = <S>\n<S> ::= 'a'\n");
            String fixed = apply(doc.analysis().text(), editsOf(action(doc, "Insert `=`").get("edit")));
            check(fixed.startsWith("\"Name\" = 'Demo'\n"), fixed);
            check(compiles(fixed), "compiles");
        });
        t.test("unused terminals and unreachable rules are removed", () -> {
            String text = CALC + "Spare = {Digit}+\nSpare @= { Source = Lexer }\n<Lost> ::= Id\n";
            Document doc = document(text);
            String noSpare = apply(text, editsOf(action(doc, "Remove unused terminal `Spare`").get("edit")));
            check(!noSpare.contains("Spare") && noSpare.contains("<Lost>"), noSpare);
            String noLost = apply(text, editsOf(action(doc, "Remove unreachable rule `<Lost>`").get("edit")));
            check(!noLost.contains("Lost") && noLost.contains("Spare ="), noLost);
        });
        t.test("a clean grammar has no quick fixes", () -> eq(0, actions(document(CALC)).size()));
    }

    private static void hoverAndSymbols(MiniTest t) {
        t.test("hover on a nonterminal shows rules, uses, FIRST and FOLLOW", () -> {
            Document doc = document(CALC);
            String md = (String) map(map(HoverFeature.hover(doc, offsetOf(doc, "<Term> ::=", 2))).get("contents"))
                    .get("value");
            check(md.contains("<Term> ::= Number") && md.contains("2 rules") && md.contains("nullable: yes")
                    && md.contains("**FIRST** `'('`, `Id`, `Number`")
                    && md.contains("**FOLLOW** `')'`, `'+'`, `EOF`"), md);
        });
        t.test("hover on a set shows its characters; on a character code list the codes", () -> {
            Document doc = document(CALC + "Hex = {#65 .. #70}+\n");
            String set = (String) map(map(HoverFeature.hover(doc, offsetOf(doc, "{Digit19} =", 3))).get("contents"))
                    .get("value");
            check(set.contains("9 characters") && set.contains("U+0031"), set);
            String codes = (String) map(map(HoverFeature.hover(doc, offsetOf(doc, "#65", 1))).get("contents"))
                    .get("value");
            check(codes.contains("'A'") && codes.contains("U+0041") && codes.contains("6 characters"), codes);
        });
        t.test("hover on a parameter explains it; on a terminal shows its definition", () -> {
            Document doc = document(CALC);
            String p = (String) map(map(HoverFeature.hover(doc, offsetOf(doc, "Start Symbol", 2))).get("contents"))
                    .get("value");
            check(p.contains("grammar parameter") && p.contains("Required"), p);
            String term = (String) map(map(HoverFeature.hover(doc, offsetOf(doc, "Id     =", 1))).get("contents"))
                    .get("value");
            check(term.contains("Id     = {Letter}+"), term);
            eq(null, HoverFeature.hover(doc, offsetOf(doc, "::=", 1)));
        });
        t.test("FIRST and FOLLOW of a small grammar", () -> {
            Document doc = document("<S> ::= <A> 'b' | <B>\n<A> ::= 'a' <A> | <>\n<B> ::= 'c'\n");
            FirstFollow ff = doc.analysis().firstFollow();
            eq(List.of("'a'", "'b'", "'c'"), List.copyOf(ff.first("S")));
            eq(List.of("'a'"), List.copyOf(ff.first("A")));
            eq(List.of("'b'"), List.copyOf(ff.follow("A")));
            eq(List.of("EOF"), List.copyOf(ff.follow("B")));
            check(ff.nullable("A") && !ff.nullable("S"), "nullable");
        });
        t.test("document symbols list parameters, sets, terminals and rules; workspace symbols filter", () -> {
            Document doc = document(CALC);
            List<Object> symbols = SymbolFeature.documentSymbols(doc);
            eq(List.of("\"Name\"", "\"Start Symbol\"", "{Digit19}", "Number", "Id", "<Expr>", "<Term>", "<Term>"),
                    symbols.stream().map(s -> map(s).get("name")).toList());
            eq(2, SymbolFeature.workspaceSymbols(List.of(doc), "<te").size());
            eq(0, SymbolFeature.workspaceSymbols(List.of(doc), "zzz").size());
        });
        t.test("formatting is one edit for the whole text, none when formatted", () -> {
            Document messy = document("<S>   ::=   'a'\n");
            List<Object> edits = FormattingFeature.format(messy);
            eq(1, edits.size());
            eq("<S> ::= 'a'\n", apply(messy.analysis().text(), edits));
            eq(0, FormattingFeature.format(document("<S> ::= 'a'\n")).size());
        });
        t.test("semantic tokens cover names, literals, operators and comments", () -> {
            Document doc = document("! note\n<S> ::= 'a' Id /* x\n!* block\nsecond *!\n");
            @SuppressWarnings("unchecked")
            List<Integer> data = (List<Integer>) SemanticTokensFeature.full(doc).get("data");
            eq(0, data.size() % 5);
            check(data.contains(8), "comment token type");
            check(data.contains(0), "nonterminal token type");
            check(data.contains(4), "string token type");
            Document both = document("<S> ::= 'a'\n<T> ::= 'b'\n");
            @SuppressWarnings("unchecked")
            List<Integer> ranged = (List<Integer>) SemanticTokensFeature.range(both, new TextSpan(12, 24)).get("data");
            eq(3 * 5, ranged.size());
        });
    }

    private static void diagnostics(MiniTest t) {
        t.test("a syntax error is reported at its range", () -> {
            Document doc = document("<S> ::= 'a' )\n");
            var list = DiagnosticConverter.convert(doc.uri(), doc.analysis());
            check(!list.isEmpty(), "diagnostics");
            eq(1, map(list.get(0)).get("severity"));
            eq("gold", map(list.get(0)).get("source"));
        });
        t.test("a grammar that compiles gets lint warnings with their code", () -> {
            Document doc = document(CALC + "Spare = {Digit}+\n");
            var list = DiagnosticConverter.convert(doc.uri(), doc.analysis());
            eq(1, list.size());
            eq(2, map(list.get(0)).get("severity"));
            eq("unused-terminal", map(list.get(0)).get("code"));
        });
        t.test("a problem without a location is shown at the start symbol", () -> {
            Document doc = document(CALC.replace("\"Start Symbol\" = <Expr>", "\"Start Symbol\" = <Exp>"));
            var list = DiagnosticConverter.convert(doc.uri(), doc.analysis());
            Map<String, Object> range = map(map(list.get(0)).get("range"));
            eq(1, map(range.get("start")).get("line"));
        });
        t.test("a clean grammar has no diagnostics", () -> eq(0, document(CALC).analysis().diagnostics().size()));
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
