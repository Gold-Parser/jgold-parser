# Language server for `.grm` grammars

`gold-parser-generator lsp` is a language server for GOLD grammar files. It gives any LSP-capable editor:

| Feature | LSP request | What it does |
|---|---|---|
| Squiggles | `textDocument/publishDiagnostics` | Syntax errors, undefined symbols and warnings from the grammar compiler, at the right range, plus `lint` warnings for a grammar that compiles |
| Go to definition | `textDocument/definition` | `<Nonterminal>`, `{Set}` and terminal names jump to where they are defined (all rules of a nonterminal) |
| Find references | `textDocument/references` | Every definition and use of the name under the cursor |
| Rename | `textDocument/prepareRename`, `textDocument/rename` | Renames a nonterminal, set or terminal everywhere in the file |
| Completion | `textDocument/completion` | Context-sensitive, see [Completion](#completion) |
| Quick fixes | `textDocument/codeAction` | Applies the compiler's suggestion, fixes undefined names and the start symbol, removes unused definitions |
| Hover | `textDocument/hover` | Rules, uses, FIRST/FOLLOW sets, set contents, character codes, parameter help; see [Hover](#hover) |
| Outline | `textDocument/documentSymbol`, `workspace/symbol` | Every parameter, set, terminal and rule; search over the open grammars |
| Format document | `textDocument/formatting` | The same formatter as `fmt` (see the README); one edit for the whole text, none if already formatted |
| Syntax highlighting | `textDocument/semanticTokens/full`, `.../range` | Marks every name, literal, operator and comment with a token type; colours are configurable |

How to set it up in an editor, step by step: [lsp-usage.md](lsp-usage.md).

The server needs no dependency besides the JDK (21 or later). Text is synchronised in full; positions are UTF-16 based,
as LSP says.

## Options

| Option | Meaning |
|---|---|
| `--stdio` | Talk LSP on standard input / output. This is the default when `--port` is not given. |
| `--port <n>` | Listen for a TCP client on port `n` instead (`0` picks a free port and prints it). One client is served, then the server ends. |
| `--host <name>` | Address to listen on with `--port`. Default `127.0.0.1`, so only this computer can connect. `--host` needs `--port`. |
| `-v`, `--verbose` | Print a banner (server and Java version, OS, process id, working directory, transport, host, port) and trace every connection and message (`<- method`, `-> response (id n)`) to standard error. |
| `--log-file <file>` | Also write the banner, every message and all errors to this file (appended; the folder is created). The file gets everything, with or without `--verbose`. |
| `--log-dir <dir>` | Like `--log-file`, in a new file `gold-lsp-<date>-<time>-<pid>.log` in that folder: one file per run. |

`--log-file` and `--log-dir` cannot be combined. With standard input / output nothing but protocol messages is written to
standard output; the server's own messages go to standard error. Exit code: `0` when the client sent `shutdown` and
`exit`, `1` when the connection ended without a shutdown or the server failed, `2` for a usage error.

Example for debugging an editor integration:

```bash
gold-parser-generator lsp --stdio --verbose --log-dir ~/.cache/gold-lsp
gold-parser-generator lsp --port 5007 -v          # then point the editor at localhost:5007
```

## What is reported

* **Diagnostics** come from the same code as `compile` and `lint`: syntax errors (with "add `=` here" help), undefined
  nonterminals and sets, a missing or unknown start symbol, unrecognised parameters, and for a grammar that compiles
  the lint findings (`unused-terminal`, `unreachable`, `non-productive`, `left-recursion`, `never-reduced`,
  `conflict`), each with its check as `code`. A problem without a place in the text is shown on the `"Start Symbol"`
  line, or the first line. Diagnostics are computed shortly (200 ms) after the last change.
* **Definition, references, rename** work from the tokens of the text, so they work while the grammar does not compile.
  Names are compared without regard to case, as GOLD does. A nonterminal has one definition per rule; a literal such
  as `'+'`, a predefined set such as `{Letter}`, a parameter and the terminals of a lexical group (`Comment Start`) are
  not renamed. A new name that is already defined is refused.
* **Quick fixes**: insert the token the parser expects; change an undefined nonterminal or set to a similar name, or
  define it (`<X> ::= <>` at the end, `{X} = []` above the use); set or add the start symbol; remove an unused terminal
  (with its `@=` attributes) or an unreachable rule.

## Completion

What is offered depends on where the cursor is:

| Cursor | Items |
|---|---|
| after `<` | the nonterminals of the grammar (`>` is added) |
| inside `{` of a set or terminal definition | the sets of the grammar, then the predefined ones (`Letter`, `Digit`, `Printable`, ...) |
| after `=` of a terminal or set | `{Set}` names |
| in a rule body | `<Nonterminals>` and the declared terminals |
| inside the quotes of a parameter name | the parameters GOLD knows, with a description |
| after `"Case Sensitive" =` and similar | `True` / `False`; `Windows-1252` / `None`; for `"Start Symbol"` the nonterminals; for `"Virtual Terminals"` the terminals |
| inside `Name @= { }` | `Type`, `Source` for a terminal; `Advance`, `Ending`, `Nesting` for a lexical group; then the values (`Noise`, `Virtual`, `Token`, `Open`, `All`, ...) |
| at the start of a line | templates: each parameter, `<Rule> ::=`, `{Set} =`, `Terminal =`, `Terminal @= { }` |
| inside a quoted literal | nothing |

Trigger characters: `<`, `{`, `"` and `'`.

## Hover

* **Nonterminal**: all its rules as written, number of rules and uses, whether it can be empty, its FIRST and FOLLOW
  sets (computed from the rules in the text; `EOF` follows the start symbol).
* **Terminal**: its definition and attributes and its uses; an undeclared bare word or literal is an implicit literal.
* **Set**: its definition, the number of characters, the ranges (`[0-9 a-z]`) and the first characters with their
  Unicode code points; predefined sets too.
* **Character codes** `{#65 .. #70}`, `{&41}` and set literals `[abc]`: the characters they stand for.
* **Parameter** (`"Start Symbol"`, ...): what it does, the values it accepts, and its current definition.

## Syntax highlighting

Semantic token types (the legend is sent in `initialize`): `type` nonterminals, `enumMember` terminals, `struct`
sets, `property` parameter names, `string` literals, `regexp` set literals `[...]`, `number` character codes,
`operator` (`::= = | + - ( ) * ?` and `<>`), `comment`, `keyword` bare words in rules and attribute values,
`parameter` attribute names. Modifiers: `declaration` (the name is defined here) and `defaultLibrary` (a predefined
set).

Colours belong to the editor's theme and can be changed there. In VS Code, for example:

```json
"editor.semanticTokenColorCustomizations": {
  "[*]": {
    "rules": {
      "type:gold": "#4EC9B0",
      "enumMember:gold": "#9CDCFE",
      "struct:gold": "#DCDCAA",
      "regexp:gold": "#D16969",
      "operator:gold": "#C586C0"
    }
  }
}
```

## Using it from an editor

The server speaks LSP over standard input / output, so any generic client can start it with the command
`gold-parser-generator lsp` (or `java -jar target/gold-parser-generator-1.0.0.jar lsp`) for files ending in `.grm`.

Neovim (0.8+):

```lua
vim.api.nvim_create_autocmd("FileType", {
  pattern = "grm",
  callback = function()
    vim.lsp.start({ name = "gold", cmd = { "gold-parser-generator", "lsp" }, root_dir = vim.fn.getcwd() })
  end,
})
vim.filetype.add({ extension = { grm = "grm" } })
```

Emacs (eglot): `(add-to-list 'eglot-server-programs '(grm-mode . ("gold-parser-generator" "lsp")))`.
Helix `languages.toml`: a `[language-server.gold]` with `command = "gold-parser-generator"`, `args = ["lsp"]`, and a
`[[language]]` named `grm` with `file-types = ["grm"]` and `language-servers = ["gold"]`.

## Design

`com.goldparser.lsp` is split in layers, each class with one job:

| Package | Contents |
|---|---|
| `lsp.json` | `Json` codec (`JsonParser`, `JsonWriter`, `JsonObject`), no dependencies |
| `lsp.rpc` | `MessageReader` / `MessageWriter` (`Content-Length` framing), `RpcConnection` (dispatch by method name), `RpcException` |
| `lsp.transport` | `Transport` with `StdioTransport` and `TcpTransport` |
| `lsp.log` | `ServerLog` with `ConsoleLog`, `FileLog`, `CompositeLog` |
| `lsp.analysis` | `GrammarIndex` (every name, definition and use, found from the scanner's tokens), `LineIndex`, `FirstFollow`, `SetEvaluator`, `GrammarChecker` (compile + lint), `DocumentStore` |
| `lsp.feature` | one class per feature (`DefinitionFeature`, `RenameFeature`, `CompletionFeature`, `QuickFixFeature`, `HoverFeature`, ...) with small strategies behind them (`CompletionSource`, `QuickFix`, `OccurrenceHover`) |
| `lsp.server` | `LspServer`, `Lifecycle`, request and notification handlers, `DiagnosticsPublisher` |

The server reuses `MetaScanner`, `MetaLanguageParser`, `GrammarCompiler`, `SourceLinter` (also used by `lint`),
`ParseDiagnostics` and `GrammarFormatter`. A new feature is a class in `lsp.feature` plus one registration line in
`FeatureHandlers` and, if the client needs to be told, one in `Capabilities`.
