# GOLD-style LALR(1) Parser Generator & Runtime (Java 17+)

A modular parser generator and runtime engine inspired by the GOLD Parser architecture. Zero third-party
dependencies (tests use a tiny built-in runner).

## Quick start

```bash
./build.sh          # compile + run the tests (JDK 17+ only; compiled at Java 17 language level)
./build.sh run      # ... and run the arithmetic demo (com.goldparser.demo.Main)
./build.sh run      # pass your own expressions: java -cp target/classes com.goldparser.demo.Main "1+2*3"
```
Maven users: `mvn package` then `java -jar target/gold-parser-generator-1.0.0.jar`.

## Command line

```bash
./build.sh                                   # once
bin/gold-parser-generator                    # usage
bin/gold-parser-generator compile samples/calc.grm -o calc.cgt [--conflicts shift] [-v]
bin/gold-parser-generator dumpcgt calc.cgt [-o calc.txt]
bin/gold-parser-generator <command> --help
```
Exit codes: 0 success, 1 failure (bad grammar, conflicts, unreadable file), 2 invalid usage.

**Adding a command:** implement `com.goldparser.cli.Command` (name, description, help, execute) in its own class and add one line
to `CommandRegistry.withDefaults()` (or call `registry.register(new MyCommand())` from your own `main`). The runner already
handles `--help`, the command list and error-to-exit-code mapping, so a command only contains its own logic.

## Generating code from program templates

```bash
bin/gold-parser-generator compile samples/calc.grm -o calc.cgt
bin/gold-parser-generator skeleton calc.cgt templates/Java_-_Constants_Only.pgt          # -> calc.java
bin/gold-parser-generator skeleton calc.cgt templates/XML.pgt -o calc.xml
```
`skeleton <grammar> <template> [-o file]` applies a GOLD program template (`.pgt`) to a compiled grammar (`.cgt` or
`.json`). All 15 templates in `templates/` work; the format is described in `docs/program-templates.md`.

Template engines sit behind one interface, `com.goldparser.template.TemplateEngine`
(`name()`, `templateExtensions()`, `generate(templateFile, request)`). `TemplateEngineRegistry` picks the engine by the
template's file extension, so a new template language is one class plus `registry.register(...)`; `SkeletonCommand`
and the rest of the tool do not change. The built-in `PgtTemplateEngine` lives in `com.goldparser.template.pgt`.

PGT behaviour worth knowing (details in the Javadoc of `IdentifierGenerator`, `ScopeFactory`, `PgtRenderer`):
* Variables are matched ignoring case and hyphens (`%CharSetIndex%` = `%Char-Set-Index%`); `.XML` and `.Padded` work on any
  variable; text that only looks like a variable (`printf("%s")`) is left untouched.
* `##PRODUCTIONS`/`##PROPERTIES`/`##GROUP-TABLE` (the newer spellings) are supported alongside `##RULES`/`##PARAMETERS`.
* A setting such as `##DELIMITER` inside a block applies to that whole block; at the top level it applies from there on.
* Identifiers: symbols are `prefix+name` (`Symbol_AddExp`, punctuation spelled out: `Symbol_Minus`, `Symbol_Lteq`); rules are the
  head plus the terminals of the body (`Rule_AddExp_Plus`); duplicates get a numeric suffix. These naming rules are my
  reconstruction of the GOLD Builder's output, not specified in the template documentation.
* Templates are read as UTF-8 (falling back to ISO-8859-1) and output keeps the template's own line endings.
* Group `%Advance%` is written as 0 (Token) / 1 (Character) and `%Ending%` as 0 (Open) / 1 (Closed).

## Pipeline

```
.grm text ──MetaLanguageParser──▶ GrammarDefinition ◀── GrammarBuilder (fluent API)
                                        │
                                  GrammarCompiler ── DfaTableBuilder  (regex → NFA → DFA)
                                        │          └─ LalrTableBuilder (LR(0) + lookahead propagation)
                                        ▼                    └─ ConflictResolutionStrategy
                                 CompiledGrammar  ◀──▶ SerializationStrategy (CGT v1.0 | JSON | yours)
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
| `io` | `SerializationStrategy`, CGT v1.0 binary, JSON, `SerializationRegistry` |
| `visitor` | `ParseTreeVisitor`, `TreePrinter`, `SourceTextVisitor` |
| `template` / `template.pgt` | `TemplateEngine` interface, `TemplateEngineRegistry`, `GenerationRequest`; the `.pgt` engine (parser, renderer, identifiers) |
| `cli` | `GoldParserGenerator` (main), `Command`, `CommandRegistry`, `CommandLineRunner`, `CompileCommand`, `DumpCgtCommand`, `SkeletonCommand`, `Arguments` |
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
* Default conflict policy is strict (as in GOLD). Precedence declarations are an extension: GOLD has none.
* CGT v1.0 cannot store group attributes; groups are rebuilt from the `X Start/End/Line` names. JSON is lossless.
* An EGT (v5) writer is not included; implement `SerializationStrategy` and register it to add one.
* Characters are UTF-16 code units (BMP), as in GOLD's engines. No DFA minimisation and no error recovery.
