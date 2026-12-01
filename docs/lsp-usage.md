# How to use the GOLD language server

This is a step-by-step guide. For the list of features, options and design, see [lsp.md](lsp.md).

## 1. Get the server

Build the tool once (JDK 21 or later and Maven are needed):

```bash
mvn package
```

This creates `target/gold-parser-generator-1.0.0.jar` and its libraries in `target/lib`. The server is the `lsp`
command of that tool. Pick one way to start it:

```bash
bin/gold-parser-generator lsp                                  # the launcher script (Linux, macOS)
bin\gold-parser-generator.bat lsp                              # Windows
java -jar target/gold-parser-generator-1.0.0.jar lsp           # directly
```

Put the launcher on your `PATH` (or use the absolute path to it) so your editor can start it. Run
`gold-parser-generator lsp --help` to check that it works.

The editor starts the server itself and talks to it over standard input / output. You do not run it by hand, except to
debug (see [step 4](#4-debug-a-connection)).

## 2. Connect your editor

Every editor needs three things: the command (`gold-parser-generator lsp`), the file type (`*.grm`) and a language
name. Use `grm` below.

### Neovim (0.8 or later)

```lua
vim.filetype.add({ extension = { grm = "grm" } })
vim.api.nvim_create_autocmd("FileType", {
  pattern = "grm",
  callback = function()
    vim.lsp.start({
      name = "gold",
      cmd = { "gold-parser-generator", "lsp" },
      root_dir = vim.fn.getcwd(),
    })
  end,
})
```

Semantic highlighting is on by default. Useful keys: `K` hover, `gd` definition, `grr` references,
`grn` rename, `gra` code action, `<C-x><C-o>` completion (or use a completion plugin), and
`:lua vim.lsp.buf.format()` to format.

### Emacs (eglot)

```elisp
(define-derived-mode grm-mode prog-mode "GOLD")
(add-to-list 'auto-mode-alist '("\\.grm\\'" . grm-mode))
(with-eval-after-load 'eglot
  (add-to-list 'eglot-server-programs '(grm-mode . ("gold-parser-generator" "lsp"))))
```

Open a `.grm` file and run `M-x eglot`.

### Helix

In `languages.toml`:

```toml
[language-server.gold]
command = "gold-parser-generator"
args = ["lsp"]

[[language]]
name = "grm"
scope = "source.grm"
file-types = ["grm"]
language-servers = ["gold"]
```

### Sublime Text (LSP package)

Install the **LSP** package, then add to *Preferences > Package Settings > LSP > Settings*:

```json
{
  "clients": {
    "gold": {
      "enabled": true,
      "command": ["gold-parser-generator", "lsp"],
      "selector": "source.grm | text.plain & source.grm"
    }
  }
}
```

If Sublime does not know the `.grm` syntax, use a selector such as `"selector": "text.plain"` and enable the client
only for your grammar projects.

### IntelliJ IDEA / other JetBrains IDEs

Install the **LSP4IJ** plugin, then *Settings > Languages & Frameworks > Language Servers > + New Language Server*:
command `gold-parser-generator lsp`, and in the *Mappings* tab map the file name pattern `*.grm` to the server.

### Visual Studio Code

VS Code needs a small extension to start a server. Create a folder with these two files, then run
`npm install` in it and open it in VS Code with `F5` (or package it with `vsce package`).

`package.json`:

```json
{
  "name": "gold-grammar",
  "version": "0.0.1",
  "engines": { "vscode": "^1.80.0" },
  "main": "./extension.js",
  "activationEvents": ["onLanguage:grm"],
  "contributes": {
    "languages": [{ "id": "grm", "extensions": [".grm"], "aliases": ["GOLD grammar"] }],
    "configuration": {
      "properties": {
        "gold.server.path": { "type": "string", "default": "gold-parser-generator" },
        "gold.server.args": { "type": "array", "default": [] }
      }
    }
  },
  "dependencies": { "vscode-languageclient": "^9.0.1" }
}
```

`extension.js`:

```js
const vscode = require("vscode");
const { LanguageClient } = require("vscode-languageclient/node");

let client;
exports.activate = () => {
  const cfg = vscode.workspace.getConfiguration("gold.server");
  const command = cfg.get("path");
  const args = ["lsp", ...cfg.get("args")];
  client = new LanguageClient("gold", "GOLD grammar",
    { command, args },
    { documentSelector: [{ language: "grm" }] });
  client.start();
};
exports.deactivate = () => client && client.stop();
```

To change colours, see [Colours](#5-change-the-colours).

### Any other editor

Any editor with a generic LSP client works: start `gold-parser-generator lsp` over standard input / output for
`*.grm` files. No initialization options are needed.

## 3. What you get, and how to try it

Open a grammar, for example `samples/calc.grm`.

| Do this | Result |
|---|---|
| Make a mistake, e.g. delete the `=` of a terminal | a squiggle with the parser's message; the quick fix **Insert `=`** repairs it |
| Use `<Foo>` that no rule defines | an error; quick fixes **Change to `<Foo2>`** (similar name) or **Define rule `<Foo>`** |
| Leave a terminal unused | a warning (`unused-terminal`); quick fix **Remove unused terminal** |
| Put the cursor on `<Expr>` and use *Go to definition* | jumps to the rule (all rules of that nonterminal are listed) |
| *Find references* on a terminal, set or nonterminal | every definition and use |
| *Rename* a nonterminal, set or terminal | changed everywhere in the file; built-ins such as `{Letter}` and literals such as `'+'` cannot be renamed |
| Type `<` in a rule | the nonterminals of the grammar |
| Type `{` in a terminal definition | the sets of the grammar and the predefined ones |
| Start a new line | templates for parameters, rules, sets and terminals |
| Hover a nonterminal | its rules, uses, FIRST and FOLLOW sets |
| Hover `{Digit19}` or `{#65 .. #70}` | the characters in the set |
| *Document symbols* / *Workspace symbols* | outline of parameters, sets, terminals and rules; search over open grammars |
| *Format document* | the same result as `gold-parser-generator fmt` |

Diagnostics appear about 200 ms after you stop typing. They are the same findings as `compile` and `lint` print on the
command line, so a grammar without squiggles compiles.

## 4. Debug a connection

If nothing happens in the editor, run the server with tracing. Add the options to the command in your editor's
configuration:

```text
gold-parser-generator lsp --verbose --log-dir /tmp/gold-lsp
```

* `--verbose` prints a banner (versions, OS, process id, working directory, transport) and a line per message
  (`<- textDocument/hover (id 7)`, `-> response (id 7)`) to standard error. Editors show standard error in their
  "output" or "log" panel.
* `--log-dir <dir>` writes the same, plus every error with its stack trace, to a new file
  `gold-lsp-<date>-<time>-<pid>.log` per run. `--log-file <file>` appends to one file instead. Neither needs
  `--verbose`.

A healthy session starts with `<- initialize` and `-> response`, then `<- textDocument/didOpen` when you open a file.
If `<- initialize` never appears, the editor did not start the command: check the path and that Java is on the
`PATH` of the editor.

### Run it over TCP

Some editors (or debuggers) connect to a running server instead of starting it:

```bash
gold-parser-generator lsp --port 5007 --verbose       # prints: Listening on 127.0.0.1:5007
gold-parser-generator lsp --port 0                    # picks a free port and prints it
```

Point the editor at `127.0.0.1` and the port. The server serves one client and then ends. By default only this
computer can connect; `--host 0.0.0.0` listens on all addresses (do this only on a network you trust: there is no
authentication).

### Try it by hand

The protocol is plain text with a length header, so a session can be sent with a script. This small Python program
starts the server, opens a file and prints the hover text of the first rule:

```python
import json, subprocess

p = subprocess.Popen(["gold-parser-generator", "lsp"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)

def send(msg):
    body = json.dumps(msg).encode()
    p.stdin.write(b"Content-Length: %d\r\n\r\n" % len(body) + body)
    p.stdin.flush()

def read():
    length = 0
    while (line := p.stdout.readline().strip()):
        if line.lower().startswith(b"content-length"):
            length = int(line.split(b":")[1])
    return json.loads(p.stdout.read(length))

text = open("samples/calc.grm").read()
send({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"capabilities": {}}})
read()
send({"jsonrpc": "2.0", "method": "textDocument/didOpen", "params": {"textDocument":
      {"uri": "file:///calc.grm", "version": 1, "text": text}}})
send({"jsonrpc": "2.0", "id": 2, "method": "textDocument/documentSymbol",
      "params": {"textDocument": {"uri": "file:///calc.grm"}}})
while (msg := read()).get("id") != 2:
    pass                                  # skip notifications such as publishDiagnostics
print(msg["result"][0]["name"])
send({"jsonrpc": "2.0", "id": 3, "method": "shutdown"})
send({"jsonrpc": "2.0", "method": "exit"})
```

## 5. Change the colours

The server only says what a piece of text is (`type`, `enumMember`, `struct`, `property`, `string`, `regexp`,
`number`, `operator`, `comment`, `keyword`, `parameter`, with the modifiers `declaration` and `defaultLibrary`).
The colours come from your theme and can be overridden in the editor.

VS Code (`settings.json`):

```json
"editor.semanticTokenColorCustomizations": {
  "[*]": {
    "rules": {
      "type:grm": "#4EC9B0",
      "enumMember:grm": "#9CDCFE",
      "struct:grm": "#DCDCAA",
      "regexp:grm": "#D16969",
      "operator:grm": "#C586C0",
      "type.declaration:grm": { "foreground": "#4EC9B0", "bold": true }
    }
  }
}
```

(Use the language id of your extension after the colon.)

Neovim:

```lua
vim.api.nvim_set_hl(0, "@lsp.type.type.grm", { fg = "#4EC9B0" })
vim.api.nvim_set_hl(0, "@lsp.type.enumMember.grm", { fg = "#9CDCFE" })
vim.api.nvim_set_hl(0, "@lsp.typemod.type.declaration.grm", { fg = "#4EC9B0", bold = true })
```

## 6. Troubleshooting

| Problem | Cause and fix |
|---|---|
| Nothing happens, no squiggles | The server did not start. Run the command in a terminal; add `--log-dir` and read the log (step 4). Java 21 or later must be on the editor's `PATH`. |
| `Unable to access jarfile` / class not found | Run `mvn package` first, and keep `target/lib` next to the jar. |
| Errors show only after I fix a syntax error | By design: like the compiler, the semantic checks (undefined names, conflicts, lint) run when the text parses. Go to definition, references, rename, completion and hover work even with syntax errors. |
| Only some warnings appear | Conflicts and lint warnings need a grammar that compiles. |
| Rename does nothing | The name is a predefined set, a literal, a parameter or a lexical-group terminal (`Comment Start`), or the new name is already defined. The editor shows the server's message. |
| Highlighting is missing | The editor must support semantic tokens and have them enabled; check that the file is recognised as the `grm` language. |
| Positions are off with unusual characters | Positions use UTF-16 units as LSP requires; make sure the editor sends the file as UTF-8 or UTF-16 text without conversion. |
| Port already in use with `--port` | Choose another port, or use `--port 0`. |
