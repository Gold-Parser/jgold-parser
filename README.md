# GOLD-style LALR(1) Parser Generator & Runtime (Java 21)

A modular parser generator and runtime engine inspired by the GOLD Parser architecture. The parser generator and
runtime use only the JDK. The Pebble code generator uses [Pebble](https://pebbletemplates.io) 4.1.3, the project's only
dependency.

## Build

```bash
mvn package                                   # compile, run the tests, build target/gold-parser-generator-1.0.0.jar
java -jar target/gold-parser-generator-1.0.0.jar --help      # dependencies are in target/lib
```
Requires JDK 21 and Maven. `mvn package` runs the test suite (148 checks, `com.goldparser.TestRunner`) in the `test` phase
through `exec-maven-plugin`; skip it with `-Dexec.skip=true`.

Without Maven: put the Pebble, slf4j-api and unbescape jars in `PEBBLE_CLASSPATH` and use `./build.sh` (or
`./build.sh run` for the arithmetic demo, `com.goldparser.demo.Main`). With Maven installed, `./build.sh` finds the jars itself.

## Command line

```bash
bin/gold-parser-generator                    # usage (after 'mvn package')
bin/gold-parser-generator compile samples/calc.grm -o calc.cgt [--conflicts shift] [-v]
bin/gold-parser-generator compile samples/calc.grm -o calc.egt          # the extension selects the format
bin/gold-parser-generator compile samples/calc.grm --format egt         # -> calc.egt next to the grammar
bin/gold-parser-generator compile samples/dlex.grm --minimize           # merge indistinguishable lexer states
bin/gold-parser-generator gold samples/calc.grm -o calc.egt             # = compile --gold --conflicts shift
bin/gold-parser-generator dump calc.cgt|calc.egt [-o calc.txt] [-p] [-n]
bin/gold-parser-generator cgt2grm calc.cgt|calc.egt [-o calc.grm|-] [--force] [--no-comments]
bin/gold-parser-generator lint samples/calc.grm [--skip left-recursion] [--json-diagnostics]
bin/gold-parser-generator fmt --write samples/*.grm      # format grammars (--check lists those that need it)
bin/gold-parser-generator lsp [--port 5007] [-v] [--log-dir logs]   # language server for .grm files (see docs/lsp.md)
bin/gold-parser-generator <command> --help
```
Exit codes: 0 success, 1 failure (bad grammar, conflicts, unreadable file), 2 invalid usage.

### lint

`lint <grammar.grm | language.cgt>` warns about likely mistakes, shown like compiler messages with the grammar's line
(a `.cgt` has no source text, so its findings are plain lines):

| Check | Finds |
|---|---|
| `unused-terminal` | a terminal that no rule uses |
| `unreachable` | a non-terminal that cannot be reached from the start symbol |
| `non-productive` | a non-terminal that derives no sentence (an error when it is the start symbol) |
| `left-recursion` | direct, indirect, or hidden behind something that can be empty (direct is normal for LALR: `--skip left-recursion`) |
| `never-reduced` | a rule the parser table never reduces, usually the loser of a conflict |
| `conflict` | each LALR conflict with the shortest input that causes it and the competing actions (`.grm` only) |

`--skip a,b` turns checks off; `--json-diagnostics` prints all findings as one JSON document on stdout (each has a `code`).
Exit codes: 0 nothing found, 1 findings, 2 usage error, unreadable file or a grammar that does not compile.
The conflict input comes from a search of the canonical LR(1) automaton (`ConflictInput`), so a dangling else is shown as
`if Id then if Id then Id else`; a conflict that only LALR has (merged lookaheads) is explained with the shortest prefix
reaching its state, and says so.

### lsp

`lsp [--stdio | --port <n> [--host <name>]] [-v] [--log-file <file> | --log-dir <dir>]` runs a language server for `.grm`
files: diagnostics, go to definition, find references, rename, completion, quick fixes, hover (rules, FIRST/FOLLOW, set
contents), outline, workspace symbols, formatting and semantic highlighting. See [docs/lsp.md](docs/lsp.md); a Visual Studio Code extension is in `editor/vscode`.

### fmt

`fmt [--write | --check] [--eol lf|crlf] [file...]` formats `.grm` files; only white space changes. One file prints to
standard output, no file (or `-`) reads standard input, several files need `--write` or `--check` (`--check` exits 1 if
any file needs formatting). Neighbouring definitions (no blank line or comment between them; rules and other
definitions apart) get right-aligned `=` / `@=` / `::=`; rule continuation lines start with `|` under the operator; rule
tokens are separated by one space; trailing comments line up; at most one blank line in a row; one line break at the end;
no trailing white space. Terminal patterns keep their own spacing. A definition with a lexical error, a block comment
inside it, or something other than symbols and `|` in a rule is copied as it is. Encodings (UTF-8, UTF-8 with mark,
UTF-16 with mark) and the file's line breaks are kept. `GrammarFormatter` compares its result with the input (tokens and
non-white-space characters) and returns the input if they differ.

**Adding a command:** implement `com.goldparser.cli.Command` (name, description, help, execute) in its own class and add one line
to `CommandRegistry.withDefaults()` (or call `registry.register(new MyCommand())` from your own `main`). The runner already
handles `--help`, the command list and error-to-exit-code mapping, so a command only contains its own logic.

## Generating code from program templates

```bash
bin/gold-parser-generator compile samples/calc.grm -o calc.cgt
bin/gold-parser-generator skeleton calc.cgt templates/Java_-_Constants_Only.pgt          # -> calc.java
bin/gold-parser-generator skeleton calc.cgt templates/XML.pgt -o calc.xml
```
`skeleton <grammar> <template> [-o file]` applies a template (`.pgt` GOLD program template, or `.peb` Pebble template) to a
compiled grammar (`.cgt`, `.egt` or `.json`). All 15 templates in `templates/` work; the format is described in `docs/program-templates.md`.

Template engines sit behind one interface, `com.goldparser.template.TemplateEngine`
(`name()`, `templateExtensions()`, `generate(templateFile, request)`). `TemplateEngineRegistry` picks the engine by the
template's file extension, so a new template language is one class plus `registry.register(...)`; `SkeletonCommand`
and the rest of the tool do not change. The built-in `PgtTemplateEngine` lives in `com.goldparser.template.pgt`.

PGT behaviour worth knowing (details in the Javadoc of `IdentifierGenerator`, `ScopeFactory`, `PgtRenderer`):
* Variables are matched ignoring case and hyphens (`%CharSetIndex%` = `%Char-Set-Index%`); `.XML` works on any variable.
* Percent signs are read as GOLD Builder reads them: a `%` starts a name that runs to the next `%`, or to the end of the line
  *including its line break*; `%%` (any blank name) is a literal `%`; a name that is not a variable writes nothing;
  `%Col:n%` pads the line with spaces up to column `n`. So a template meaning `printf("%s")` must say `printf("%%s")`. (The
  Kessels C sample has ten unescaped lines like this; GOLD garbles them too, and so does this engine.)
* `##PRODUCTIONS`/`##PROPERTIES`/`##GROUP-TABLE` (the newer spellings) are supported alongside `##RULES`/`##PARAMETERS`.
* Settings are global and sequential, as in GOLD: `##DELIMITER` (or any setting) applies from its line and stays in effect after
  its block ends. Constant names (`%ID%`) and padding widths are fixed when a loop starts; `%Delimiter%` and the variables built
  with it (`%Symbol-List%`, `%Nesting-List%`, `%Chars.List%`, `%Chars.Range-List%`) are read when used, so a `##DELIMITER` line
  at the top of a loop body applies to every item.
* Padding follows GOLD: `%ID.Padded%` pads on the right to the longest name of the loop; `%Value.Padded%` pads the number on
  the left to the width of the largest *symbol* index (for rules too); `%Group.Padded%` likewise. GOLD defines `.Padded` for
  nothing else, so other `.Padded` variables are empty.
* `%Output-File%`, `%Output-File-Base%`, `%Output-File-Path%` and `%Output-Path%` work everywhere in a template.
* Lists join with the delimiter exactly (no added space); a run of two or more characters in `%Chars.Range-List%` is written
  `first<range chars>last`. Rules have `%Name%` (`<Head>`) and `%Symbol-List%`; groups have `%Nesting-List%`; inside
  `##NESTED-GROUPS`, `%Nested-Index%` is the position in the list and `%Nested-Name%` the nested group's name.
* Identifiers follow GOLD Builder's own algorithm (`ProgramTemplate.cs`, `BuilderUtility.cs`), see `IdentifierGenerator`:
  a symbol is `prefix + separator + name`; in the name spaces vanish and punctuation is spelled out (`+` is `Plus`,
  `(` is `LParen`, `<=` is `LtEq`, `Block-Start` is `BlockMinusStart`); a rule is its head plus the *content* terminals of its
  body, each after the separator (`Rule_AddExp_Plus`), unless `##ID-USE-RULE-BODY False`; a duplicate name (ignoring case)
  gets `2`, `3`, ... appended with no separator.
* `##ID-CASE` is applied to the finished identifier, so there are no word boundaries: `Uppercase` gives `ADDEXP`, `Propercase`
  (or `PascalCase`) gives `Addexp`, `CamelCase` and `Lowercase` both give `addexp`, and the default, `AsIs` (also `None`),
  keeps `AddExp`. Any other word also means as is, as in GOLD.
* Tag lines start with `##` in the first column (an indented `##` is text). A value is trimmed, and if it is wrapped in single
  quotes they are removed and it is trimmed again; there is no escape for a quote. Where GOLD would misread a line (a setting
  without a value opens a block, a wrong `##END-` closes whatever is open) this engine reports the line instead.
* Where blocks may stand follows GOLD: `##SYMBOLS`, `##RULES` and `##GROUPS` alone or inside their table;
  `##CHAR-SETS`, `##DFA-STATES` and `##LALR-STATES` only inside `##CHAR-SET-TABLE`, `##DFA-TABLE` and `##LALR-TABLE`.
  Settings are not allowed inside `##PARAMETERS`, header fields (`##LANGUAGE`, ...) only at the top level.
* Settings: `##ID-CASE`, `##ID-SEPARATOR`, `##ID-SYMBOL-PREFIX`, `##ID-RULE-PREFIX`, `##ID-USE-RULE-BODY`, `##DELIMITER`,
  `##RANGE-CHARS`, `##TRUE-VALUE`, `##FALSE-VALUE` and `##UNSET-VALUE` (what `%Group%` shows for a symbol in no group).
  `%Kind%` is the symbol's type, except 6 for the start symbol of a `Comment Line` group, as in GOLD.
* Templates are read as UTF-8 (falling back to ISO-8859-1) and output keeps the template's own line endings.
* Group `%Advance%` is written as 0 (Token) / 1 (Character) and `%Ending%` as 0 (Open) / 1 (Closed).

## Pebble templates

`skeleton` also runs [Pebble](https://pebbletemplates.io) templates (`.peb` or `.pebble`), through
`com.goldparser.template.pebble.PebbleTemplateEngine`, another implementation of the same `TemplateEngine` interface.
The part of the file name before `.peb` selects the extension of the generated file: `Constants.java.peb` writes
`<grammar>.java`; `notes.peb` writes `<grammar>.txt`.

```
class {{ grammar.name | PascalCase }}Symbols {
{% for s in symbols %}
  static final int {{ s.name | SnakeUpperCase }} = {{ s.index }};
{% endfor %}
}
```

Filters: `ProperCase` (Add Exp), `Uppercase`, `Lowercase`, `PascalCase` (AddExp), `CamelCase` (addExp), `KebabCase`
(add-exp), `KebabUpperCase` (ADD-EXP), `SnakeCase` (add_exp), `SnakeUpperCase` (ADD_EXP), plus `XmlEscape`. Names are split
into words at spaces, punctuation and case changes (`HTTPServer` = HTTP + Server); a punctuation-only name is spelled out
(`+` = Plus, `<=` = Lteq). Applied to a list, a filter converts every element, so
`{{ rule.idParts | PascalCase | join("_") }}` works. `Uppercase` and `Lowercase` change the text as it is. `Capitalized` (first letter upper, the rest lower, no word splitting) is
GOLD's Propercase for finished identifiers.

The data a template sees (plain maps and lists) is listed in the Javadoc of `PebbleModel`: `grammar`, `output`, `symbols`,
`rules` (alias `productions`), `charSets`, `dfaStates`, `lalrStates` and `groups`. Output is not HTML-escaped, and an
undefined variable is an error that names the template line. As everywhere in Pebble, the newline right after a tag
(`{% ... %}`, `{{ ... }}`) is not output; end a line with an extra blank line when the last thing on it is `{{ ... }}`.

### Converting a program template

```bash
bin/gold-parser-generator pgt2pebble templates/Java_-_Constants_Only.pgt     # -> Java_-_Constants_Only.java.peb
bin/gold-parser-generator skeleton calc.cgt Java_-_Constants_Only.java.peb
```
`pgt2pebble` turns `##SYMBOLS` blocks into `{% for %}` loops, `%Variables%` into `{{ ... }}`, and the `##ID-*` and
`##DELIMITER` settings into filters and `loop.last` expressions. All 15 sample templates convert to Pebble templates whose
output equals the PGT engine's output for the calc, group and Simple sample grammars (including duplicate rule names);
the test suite checks this. One difference is reported as a warning: `%ID.Padded%` is written without padding, because Pebble cannot measure the longest
name in a loop (`%Value.Padded%` and `%Group.Padded%` are converted exactly). `%Col:n%` becomes the Pebble function `col(n)`.
A setting changed in the middle of a loop body takes effect at its line in the converted template on every pass, where GOLD shows
it from the second pass on; a directive before the text, the usual way, behaves identically.

## Pipeline

```
.grm text ──MetaLanguageParser──▶ GrammarDefinition ◀── GrammarBuilder (fluent API)
                                        │
                                  GrammarCompiler ── DfaTableBuilder  (regex → NFA → DFA)
                                        │          └─ LalrTableBuilder (LR(0) + lookahead propagation)
                                        ▼                    └─ ConflictResolutionStrategy
                                 CompiledGrammar  ◀──▶ SerializationStrategy (CGT v1.0 | EGT v5.0 | JSON | yours)
                                        │
                  LalrParser ── LexicalAnalysis (DfaLexer) ── ParserPhase state machine
                                        ▼
                                 Reduction tree ──▶ ParseTreeVisitor
```

## Packages

| Package | Responsibility |
|---|---|
| `model` | Immutable compiled-grammar model: sealed `Symbol` (`Terminal`/`NonTerminal`/`SpecialSymbol`), sealed `LalrAction`, `CharSet`, `DfaState`, `Production`, `LexicalGroup`, `CompiledGrammar` |
| `grammar` | Front end: GOLD meta-language scanner/parser, `GrammarBuilder`, `RegexNode`, predefined sets |
| `generator` | `GrammarCompiler`, DFA + LALR(1) builders, conflict strategies, `GenerationListener` |
| `engine` | `LalrParser`, `DfaLexer`, `Token`, `Reduction`, factories, listeners, results |
| `engine.state` | State pattern: `Scan`, `Shift`, `Reduce`, `Goto`, `Accept`, `SyntaxError`, `LexicalError` phases |
| `io` | `SerializationStrategy`, CGT v1.0 and EGT v5.0 binary formats (sharing `GoldRecords`), JSON, `SerializationRegistry` |
| `visitor` | `ParseTreeVisitor`, `TreePrinter`, `SourceTextVisitor` |
| `template` | `TemplateEngine` interface, `TemplateEngineRegistry`, `GenerationRequest`, shared `NameWords` / `TemplateFiles` / `Xml` |
| `template.pgt` | the `.pgt` engine (parser, renderer, identifiers) and `PgtToPebbleConverter` |
| `template.pebble` | the Pebble engine, its data model (`PebbleModel`), and the naming filters |
| `format` | `GrammarFormatter` (whitespace-only grammar formatter), `TextFile` (encoding and byte-order mark) |
| `lint` | `GrammarLinter` and its checks, `SourceLinter`, `ConflictInput` (shortest conflicting input), `GrammarFacts` |
| `lsp.json`, `lsp.rpc`, `lsp.transport`, `lsp.log` | dependency-free JSON codec, JSON-RPC connection with `Content-Length` framing, stdio / TCP transports, log sinks |
| `lsp.analysis`, `lsp.feature`, `lsp.server` | `GrammarIndex` (names found from tokens), `FirstFollow`, `SetEvaluator`; one class per language feature; the server and its handlers |
| `cli` | `GoldParserGenerator` (main), `Command`, `CommandRegistry`, `CommandLineRunner`, `CompileCommand`, `LintCommand`, `FmtCommand`, `LspCommand`, `DumpCgtCommand`, `DumpEgtCommand`, `SkeletonCommand`, `Pgt2PebbleCommand`, `Arguments` |
| `demo` | `Main` and `ExpressionEvaluator` |

## Patterns and principles

* **Command**: one class per CLI command, discovered through `CommandRegistry`.
* **Builder**: `GrammarBuilder` (+ `RuleBuilder`), `DfaState.Builder`, `CompiledGrammar.Builder`, `GrammarCompiler.Builder`.
* **Strategy**: `ConflictResolutionStrategy` (`Strict`, `ShiftOverReduce`, `Precedence`), `SerializationStrategy`.
* **Visitor**: `ParseNode.accept(ParseTreeVisitor)`; semantic code lives outside the grammar.
* **Factory / Abstract Factory**: `TokenFactory`, `ParserComponentFactory`, `Symbol.create`, `LalrAction.of`.
* **State**: `ParserPhase` (sealed) drives the pushdown automaton.
* **Observer**: `GenerationListener` (stages, warnings, conflicts), `ParseListener` (tokens, shifts, reductions, errors), `SemanticActionListener`.
* **SOLID**: generator/engine/io are separate packages; engine depends on `CompiledGrammar`, `LexicalAnalysis` and factories only;
  new formats or conflict policies need no change to existing classes.

## Supported GOLD meta-language

Properties (`"Name"`, `"Case Sensitive"`, `"Start Symbol"`, `"Auto Whitespace"`, `"Virtual Terminals"`, ...), character sets
(`{Name}`, `[literal]`, `{#65}`, `{&41 .. &5A}`, `{&09, &0A}`, `+` / `-`), predefined sets, terminals with `| * + ? ( )`,
implicit literal terminals in rules, lexical groups (`X Start` / `X End` / `X Line`) with `Advance`, `Ending`, `Nesting`
attributes, `Type`/`Source` terminal attributes, nullable rules (`<>`), `!` and nested `!* *!` comments.

## Design notes and limitations

* Like GOLD, the accept state is reached by a goto on the start symbol; the tree root is the start symbol's `Reduction`.
* Lexical ties: literal (keyword) terminals beat pattern terminals; remaining ties go to the first declared, with a warning.
* Line groups (`Comment Line = '//'`) end at the `NewLine` terminal, which is created if you do not define it. An explicit
  `Whitespace = {Whitespace}+` is adjusted so that it does not also match line breaks (GOLD does the same); otherwise it would
  win the tie, and the longest match when the break is followed by an indent, and the comment would never end.
* `compile --minimize` merges lexer DFA states that cannot be told apart (`DfaMinimizer`, Moore's partition refinement; plugged
  in as a decorator, `MinimizingDfaTableBuilder`). Two states merge only if they accept the same symbol and, for every
  character, both lack a transition or both lead to merged states, so the lexer accepts the same text with the same symbols
  and fails at the same character; a state with no way out is never merged with a missing transition. The state count
  always drops or stays; the character set table can grow by a few entries, because merged edges union their sets
  (`dlex.grm`: 740 to 688 states, the true minimum). It is off by default.
* Default conflict policy is strict (as in GOLD). Precedence declarations are an extension: GOLD has none.
* CGT v1.0 cannot store group attributes; groups are rebuilt from the `X Start/End/Line` names. JSON is lossless.
* `compile` writes CGT by default; the extension of `-o` (`.cgt`, `.egt`, `.json`) or `--format` selects the format.
* EGT v5.0 (`EgtSerializationStrategy`) stores groups natively. Details that differ from the in-memory model:
  * the file has no start symbol; on load it is the nonterminal whose goto from the initial LALR state reaches the
    accepting state;
  * the file has no case-sensitivity flag (it is built into the DFA); this writer adds a `Case Sensitive` property
    (index 8), which other engines ignore, and files without it load as case-insensitive, GOLD's default;
  * character sets of Unicode planes other than 0 load as empty, because the model is limited to the BMP;
  * a group without a container or end symbol (only possible after loading a CGT file) cannot be written;
  * `dump` also prints (for an .egt) the properties stored in the file, such as `Generated By`, which the model has no field for.
* The EGT writer's output was checked against the reference loader (`EgtGrammar.java`) for all sample grammars. No
  EGT file produced by GOLD Builder itself was available, so reading such files is tested with a hand-built file that
  follows the reference layout.
* Characters are UTF-16 code units (BMP), as in GOLD's engines. No error recovery.

## Error reporting

* `LalrParser` recovers after a syntax error and reports several per input (`maxErrors(n)` limits it; `1` stops at
  the first). Messages list every terminal the table would accept: `Unexpected /: '/'. Expected: '(', '-', Number.`
* Tokens and reductions carry start and end positions (line, column, absolute offset).
* `ParseDiagnostics.of(result)` yields `Diagnostic` objects (position, expected list, message, labels), rendered by
  `TextDiagnosticRenderer` (rustc style, with underlined source) or `JsonDiagnosticRenderer`.
* `compile` prints grammar errors in that style; `--json-diagnostics` prints one line of JSON on standard error.

## Tests

One small file per feature under `src/test/java/com/goldparser/<package>/*Test.java`, run together by
`com.goldparser.testing.AllTests` (and each alone through its own `main`).
