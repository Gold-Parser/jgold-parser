# GOLD-style LALR(1) Parser Generator & Runtime (Java 17+)

A modular parser generator and runtime engine inspired by the GOLD Parser architecture. Zero third-party
dependencies (tests use a tiny built-in runner).

## Quick start

```bash
./build.sh          # compile + run the tests (JDK 17+ only)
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
| `cli` | `GoldParserGenerator` (main), `Command`, `CommandRegistry`, `CommandLineRunner`, `CompileCommand`, `DumpCgtCommand`, `Arguments` |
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
